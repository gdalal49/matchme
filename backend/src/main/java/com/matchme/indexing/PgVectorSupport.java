package com.matchme.indexing;

/**
 * Helper for safely converting float[] embeddings into PostgreSQL {@code pgvector} text literals.
 */
public final class PgVectorSupport {

    private PgVectorSupport() {}

    public static String toLiteral(float[] vector, int expectedDimension) {
        if (vector == null || vector.length != expectedDimension) {
            int actual = vector == null ? 0 : vector.length;
            throw new IllegalArgumentException(
                    "Embedding dimension mismatch: expected " + expectedDimension + " but got " + actual
            );
        }
        StringBuilder sb = new StringBuilder(vector.length * 10 + 2);
        sb.append('[');
        for (int i = 0; i < vector.length; i++) {
            float v = vector[i];
            if (!Float.isFinite(v)) {
                throw new IllegalArgumentException("Embedding contains non-finite value at index " + i);
            }
            if (i > 0) {
                sb.append(',');
            }
            sb.append(v);
        }
        sb.append(']');
        return sb.toString();
    }
}
