import { useState } from "react";
import { api, setToken } from "../api.js";
import { ApertureIcon, ArrowLeftIcon } from "./Icons.jsx";

export default function AuthView({ initialMode = "login", onAuthenticated, onBackHome }) {
  const [mode, setMode] = useState(initialMode);
  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  const isRegister = mode === "register";

  async function handleSubmit(e) {
    e.preventDefault();
    setError("");
    setLoading(true);
    try {
      const res = isRegister
        ? await api.register({ displayName, email, password })
        : await api.login({ email, password });
      setToken(res.token);
      onAuthenticated(res.user, isRegister);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="auth-wrap">
      <div className="auth-card">
        {onBackHome && (
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            style={{ marginBottom: 10, paddingLeft: 0 }}
            onClick={onBackHome}
          >
            <ArrowLeftIcon size={14} />
            Back to home
          </button>
        )}
        <div className="auth-head">
          <div className="brand-btn" style={{ cursor: "default", padding: 0 }}>
            <span className="brand-dot">
              <ApertureIcon size={14} />
            </span>
            matchme
          </div>
          <h1>{isRegister ? "Create your account" : "Sign in to matchme"}</h1>
          <p>
            {isRegister
              ? "Organize trip photos and find shots by face or plain text."
              : "Open your trips to search photos by face, people, or scene."}
          </p>
        </div>

        <form className="auth-form" onSubmit={handleSubmit}>
          {error && <div className="notice notice-error">{error}</div>}

          {isRegister && (
            <div className="field">
              <label htmlFor="name">Name</label>
              <input
                id="name"
                className="input"
                type="text"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                placeholder="Gaurav Sharma"
                required
              />
            </div>
          )}

          <div className="field">
            <label htmlFor="email">Email</label>
            <input
              id="email"
              className="input"
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="you@example.com"
              required
            />
          </div>

          <div className="field">
            <label htmlFor="password">Password</label>
            <input
              id="password"
              className="input"
              type="password"
              minLength={isRegister ? 8 : 1}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder={isRegister ? "At least 8 characters" : "Your password"}
              required
            />
          </div>

          <button className="btn btn-primary" type="submit" disabled={loading}>
            {loading
              ? isRegister
                ? "Creating account..."
                : "Signing in..."
              : isRegister
              ? "Create account"
              : "Sign in"}
          </button>
        </form>

        <div className="auth-switch">
          {isRegister ? "Already have an account? " : "New to matchme? "}
          <button
            type="button"
            className="link-btn"
            onClick={() => {
              setMode(isRegister ? "login" : "register");
              setError("");
            }}
          >
            {isRegister ? "Sign in" : "Create an account"}
          </button>
        </div>
      </div>
    </div>
  );
}
