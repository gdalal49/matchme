"""Self-contained HTTP AI service for matchme (OpenCLIP + InsightFace).

Stateless contract called internally by the Spring Boot backend:
  - GET  /health
  - POST /embed/image   (multipart `file`)
  - POST /embed/text    (JSON `{ "text": "..." }`)
  - POST /faces/detect  (multipart `file`) -> normalized [0..1] bboxes + 512-d ArcFace embeddings
"""

from __future__ import annotations

import io
import logging
import os
from contextlib import asynccontextmanager
from typing import List

import numpy as np
import open_clip
import torch
from fastapi import FastAPI, File, HTTPException, UploadFile
from insightface.app import FaceAnalysis
from PIL import Image, ImageOps
from pydantic import BaseModel, Field

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
logger = logging.getLogger("matchme-ai")

CLIP_MODEL_NAME = os.getenv("CLIP_MODEL_NAME", "ViT-B-32")
CLIP_PRETRAINED = os.getenv("CLIP_PRETRAINED", "laion2b_s34b_b79k")
INSIGHTFACE_MODEL = os.getenv("INSIGHTFACE_MODEL", "buffalo_l")
FACE_DET_SCORE_THRESHOLD = float(os.getenv("FACE_DET_SCORE_THRESHOLD", "0.55"))

state: dict = {
    "clip_model": None,
    "clip_preprocess": None,
    "clip_tokenizer": None,
    "face_app": None,
    "device": "cuda" if torch.cuda.is_available() else "cpu",
}


def load_models() -> None:
    logger.info("Loading OpenCLIP model=%s pretrained=%s device=%s", CLIP_MODEL_NAME, CLIP_PRETRAINED, state["device"])
    clip_model, _, clip_preprocess = open_clip.create_model_and_transforms(
        CLIP_MODEL_NAME,
        pretrained=CLIP_PRETRAINED,
        device=state["device"],
    )
    clip_model.eval()
    state["clip_model"] = clip_model
    state["clip_preprocess"] = clip_preprocess
    state["clip_tokenizer"] = open_clip.get_tokenizer(CLIP_MODEL_NAME)

    logger.info("Loading InsightFace model=%s", INSIGHTFACE_MODEL)
    providers = ["CUDAExecutionProvider", "CPUExecutionProvider"] if torch.cuda.is_available() else ["CPUExecutionProvider"]
    face_app = FaceAnalysis(name=INSIGHTFACE_MODEL, providers=providers)
    face_app.prepare(ctx_id=0 if torch.cuda.is_available() else -1, det_size=(640, 640))
    state["face_app"] = face_app
    logger.info("All AI models ready")


@asynccontextmanager
async def lifespan(_app: FastAPI):
    load_models()
    yield


app = FastAPI(title="matchme-ai-service", version="0.1.0", lifespan=lifespan)


class TextEmbedRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=500)


class EmbeddingResponse(BaseModel):
    embedding: List[float]
    dim: int


class DetectedFace(BaseModel):
    bbox: List[float]  # Normalized [x, y, w, h] in range [0..1]
    score: float
    embedding: List[float]


class FaceDetectResponse(BaseModel):
    faces: List[DetectedFace]


def _normalize_vector(vec: np.ndarray) -> List[float]:
    arr = np.asarray(vec, dtype=np.float32)
    norm = float(np.linalg.norm(arr))
    if norm > 0.0:
        arr = arr / norm
    return arr.tolist()


def _read_pil_image(raw: bytes) -> Image.Image:
    try:
        image = Image.open(io.BytesIO(raw))
        image = ImageOps.exif_transpose(image).convert("RGB")
        return image
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Invalid image payload: {exc}") from exc


@app.get("/health")
def health():
    clip_ready = state["clip_model"] is not None
    face_ready = state["face_app"] is not None
    status = "ok" if (clip_ready and face_ready) else "loading"
    return {
        "status": status,
        "device": state["device"],
        "models": {
            "clip": f"{CLIP_MODEL_NAME}:{CLIP_PRETRAINED}" if clip_ready else "not_loaded",
            "face": INSIGHTFACE_MODEL if face_ready else "not_loaded",
        },
    }


@app.post("/embed/image", response_model=EmbeddingResponse)
async def embed_image(file: UploadFile = File(...)):
    if state["clip_model"] is None:
        raise HTTPException(status_code=503, detail="OpenCLIP model is not ready yet")

    raw = await file.read()
    image = _read_pil_image(raw)
    tensor = state["clip_preprocess"](image).unsqueeze(0).to(state["device"])

    with torch.no_grad():
        features = state["clip_model"].encode_image(tensor)
        features = features / features.norm(dim=-1, keepdim=True)

    vector = features.squeeze(0).cpu().numpy().astype(np.float32).tolist()
    return EmbeddingResponse(embedding=vector, dim=len(vector))


@app.post("/embed/text", response_model=EmbeddingResponse)
def embed_text(payload: TextEmbedRequest):
    if state["clip_model"] is None:
        raise HTTPException(status_code=503, detail="OpenCLIP model is not ready yet")

    text = payload.text.strip()
    if not text:
        raise HTTPException(status_code=400, detail="text must not be blank")

    tokens = state["clip_tokenizer"]([text]).to(state["device"])
    with torch.no_grad():
        features = state["clip_model"].encode_text(tokens)
        features = features / features.norm(dim=-1, keepdim=True)

    vector = features.squeeze(0).cpu().numpy().astype(np.float32).tolist()
    return EmbeddingResponse(embedding=vector, dim=len(vector))


@app.post("/faces/detect", response_model=FaceDetectResponse)
async def detect_faces(file: UploadFile = File(...)):
    if state["face_app"] is None:
        raise HTTPException(status_code=503, detail="InsightFace model is not ready yet")

    raw = await file.read()
    image = _read_pil_image(raw)
    width, height = image.size

    # InsightFace expects BGR numpy arrays (OpenCV convention).
    rgb_np = np.asarray(image, dtype=np.uint8)
    bgr_np = rgb_np[:, :, ::-1].copy()

    detected = state["face_app"].get(bgr_np)
    faces: List[DetectedFace] = []
    for face in detected:
        score = float(getattr(face, "det_score", 0.0))
        if score < FACE_DET_SCORE_THRESHOLD:
            continue

        emb = getattr(face, "normed_embedding", None)
        if emb is None:
            emb = getattr(face, "embedding", None)
        if emb is None:
            continue

        x1, y1, x2, y2 = [float(v) for v in face.bbox]
        nx = max(0.0, min(1.0, x1 / width))
        ny = max(0.0, min(1.0, y1 / height))
        nw = max(0.0, min(1.0 - nx, (x2 - x1) / width))
        nh = max(0.0, min(1.0 - ny, (y2 - y1) / height))

        faces.append(
            DetectedFace(
                bbox=[round(nx, 5), round(ny, 5), round(nw, 5), round(nh, 5)],
                score=round(score, 4),
                embedding=_normalize_vector(emb),
            )
        )

    # Sort highest confidence / largest face first so selfie detection picks the primary face.
    faces.sort(key=lambda f: (f.bbox[2] * f.bbox[3]) * f.score, reverse=True)
    return FaceDetectResponse(faces=faces)
