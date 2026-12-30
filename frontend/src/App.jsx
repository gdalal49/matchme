import { useEffect, useState } from "react";
import { api, formatBytes, getToken, setToken } from "./api.js";
import AuthImage from "./components/AuthImage.jsx";
import AuthView from "./components/AuthView.jsx";
import { ApertureIcon, UserIcon } from "./components/Icons.jsx";
import LandingPage from "./components/LandingPage.jsx";
import SelfieModal from "./components/SelfieModal.jsx";
import SharedTripView from "./components/SharedTripView.jsx";
import TripsView from "./components/TripsView.jsx";
import TripView from "./components/TripView.jsx";

function readSharedTokenFromUrl() {
  const match = window.location.pathname.match(/^\/shared\/([^/]+)\/?$/);
  return match ? decodeURIComponent(match[1]) : null;
}

export default function App() {
  const sharedToken = readSharedTokenFromUrl();
  const [user, setUser] = useState(null);
  const [checkingSession, setCheckingSession] = useState(!sharedToken && Boolean(getToken()));
  const [authScreen, setAuthScreen] = useState(null); // null (landing) | "login" | "register"
  const [activeTripId, setActiveTripId] = useState(null);
  const [showSelfieModal, setShowSelfieModal] = useState(false);
  const [selfieVersion, setSelfieVersion] = useState(0);

  useEffect(() => {
    if (sharedToken || !getToken()) return;
    api
      .me()
      .then((profile) => setUser(profile))
      .catch(() => setToken(null))
      .finally(() => setCheckingSession(false));
  }, [sharedToken]);

  // Public shared trip link bypasses landing & login entirely.
  if (sharedToken) {
    return <SharedTripView token={sharedToken} />;
  }

  if (checkingSession) {
    return (
      <div className="auth-wrap">
        <p style={{ color: "var(--muted)" }}>Loading matchme...</p>
      </div>
    );
  }

  if (!user) {
    if (!authScreen) {
      return (
        <LandingPage
          onGetStarted={() => setAuthScreen("register")}
          onSignIn={() => setAuthScreen("login")}
        />
      );
    }
    return (
      <AuthView
        initialMode={authScreen}
        onBackHome={() => setAuthScreen(null)}
        onAuthenticated={(loggedInUser, isNewAccount) => {
          setUser(loggedInUser);
          setAuthScreen(null);
          if (isNewAccount) setShowSelfieModal(true);
        }}
      />
    );
  }

  const quotaPct = Math.min(
    100,
    user.storageQuotaBytes > 0 ? (user.storageUsedBytes / user.storageQuotaBytes) * 100 : 0
  );

  function signOut() {
    setToken(null);
    setUser(null);
    setActiveTripId(null);
    setAuthScreen(null);
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <button type="button" className="brand-btn" onClick={() => setActiveTripId(null)}>
          <span className="brand-dot">
            <ApertureIcon size={14} />
          </span>
          matchme
        </button>

        <div className="topbar-right">
          <div className="quota-meter" title="Demo storage quota">
            <div className="quota-track">
              <div className="quota-fill" style={{ width: `${quotaPct}%` }} />
            </div>
            <span>
              {formatBytes(user.storageUsedBytes)} / {formatBytes(user.storageQuotaBytes)}
            </span>
          </div>

          <button type="button" className="avatar-chip" onClick={() => setShowSelfieModal(true)}>
            <span className="avatar-circle">
              {user.hasSelfie ? (
                <AuthImage src={`/api/auth/me/selfie?v=${selfieVersion}`} alt="Selfie" />
              ) : (
                <UserIcon size={13} />
              )}
            </span>
            <span>{user.displayName}</span>
          </button>

          <button type="button" className="btn btn-ghost btn-sm" onClick={signOut}>
            Sign out
          </button>
        </div>
      </header>

      {activeTripId ? (
        <TripView
          tripId={activeTripId}
          user={user}
          onBack={() => setActiveTripId(null)}
          onUserChanged={setUser}
          onOpenSelfie={() => setShowSelfieModal(true)}
        />
      ) : (
        <TripsView
          user={user}
          onOpenTrip={(id) => setActiveTripId(id)}
          onOpenSelfie={() => setShowSelfieModal(true)}
        />
      )}

      {showSelfieModal && (
        <SelfieModal
          user={user}
          onClose={() => setShowSelfieModal(false)}
          onSaved={(updated) => {
            setUser(updated);
            setSelfieVersion((v) => v + 1);
          }}
        />
      )}
    </div>
  );
}
