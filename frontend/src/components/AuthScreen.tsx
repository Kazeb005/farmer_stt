import { useState } from "react";
import { ArrowRight, Check, Leaf } from "lucide-react";
import type { Session } from "../api";
import { login, register } from "../services";
import { TextField } from "./shared";

export function AuthScreen({
  onAuthenticated,
}: {
  onAuthenticated: (session: Session) => void;
}) {
  const [mode, setMode] = useState<"login" | "register">("login");
  const [values, setValues] = useState({
    username: "",
    email: "",
    identifier: "",
    password: "",
  });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  async function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      const response = mode === "register"
        ? await register({
            username: values.username,
            email: values.email,
            password: values.password,
          })
        : await login({ identifier: values.identifier, password: values.password });
      if (mode === "register") {
        setMode("login");
        setValues({
          username: "",
          email: "",
          identifier: response.username,
          password: "",
        });
        setError("Account created. Sign in to open your farm workspace.");
      } else onAuthenticated(response);
    } catch (issue) {
      setError(
        issue instanceof Error ? issue.message : "Authentication failed",
      );
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="auth-screen">
      <section className="auth-story">
        <div className="auth-brand">
          <span className="brand-mark">
            <Leaf size={19} />
          </span>
          fieldnote<span className="brand-period">.</span>
        </div>
        <div className="auth-story-copy">
          <span className="welcome-kicker">
            <span className="live-dot" /> A BETTER VIEW OF YOUR FARM
          </span>
          <h1>
            Rooted in the
            <br />
            work. Ready for
            <br />
            <em>what's next.</em>
          </h1>
          <p>
            Bring your fields, crops and harvest into one thoughtful workspace.
          </p>
        </div>
        <div className="auth-story-art">
          <div className="auth-sun" />
          <div className="auth-field field-a" />
          <div className="auth-field field-b" />
          <div className="auth-field field-c" />
          <span className="auth-plant p-a">
            <i />
            <b />
          </span>
          <span className="auth-plant p-b">
            <i />
            <b />
          </span>
        </div>
        <div className="auth-footnote">FIELDNOTE / KEEP GROWING</div>
      </section>
      <section className="auth-form-side">
        <div className="auth-form-wrap">
          <div className="auth-mobile-brand">
            <span className="brand-mark">
              <Leaf size={18} />
            </span>
            fieldnote<span className="brand-period">.</span>
          </div>
          <span className="eyebrow">YOUR FARM WORKSPACE</span>
          <h2>
            {mode === "login" ? "Welcome back." : "Start your farm record."}
          </h2>
          <p className="auth-subtitle">
            {mode === "login"
              ? "Sign in to pick up where you left off."
              : "A few details and you’re ready to begin."}
          </p>
          <div className="auth-tabs">
            <button
              className={mode === "login" ? "selected" : ""}
              onClick={() => {
                setMode("login");
                setError("");
              }}
            >
              Sign in
            </button>
            <button
              className={mode === "register" ? "selected" : ""}
              onClick={() => {
                setMode("register");
                setError("");
              }}
            >
              Create account
            </button>
          </div>
          {error && (
            <div
              className={
                error.startsWith("Account created")
                  ? "auth-success"
                  : "auth-error"
              }
              role="alert"
            >
              {error}
            </div>
          )}
          <form onSubmit={submit} className="auth-form">
            {mode === "register" ? (
              <>
                <TextField
                  label="Username"
                  name="username"
                  value={values.username}
                  onChange={(name, value) =>
                    setValues({ ...values, [name]: value })
                  }
                  required
                />
                <TextField
                  label="Email address"
                  name="email"
                  value={values.email}
                  onChange={(name, value) =>
                    setValues({ ...values, [name]: value })
                  }
                  type="email"
                  required
                />
              </>
            ) : (
              <TextField
                label="Username or email"
                name="identifier"
                value={values.identifier}
                onChange={(name, value) =>
                  setValues({ ...values, [name]: value })
                }
                required
              />
            )}
            <TextField
              label="Password"
              name="password"
              value={values.password}
              onChange={(name, value) =>
                setValues({ ...values, [name]: value })
              }
              type="password"
              required
            />
            {mode === "register" && (
              <small className="password-hint">
                Use at least 8 characters.
              </small>
            )}
            <button
              className="primary-button auth-submit"
              type="submit"
              disabled={busy}
            >
              {busy
                ? "Please wait…"
                : mode === "login"
                  ? "Sign in to your farm"
                  : "Create your account"}
              <ArrowRight size={17} />
            </button>
          </form>
          <div className="auth-bottom-note">
            <span>
              <Check size={14} /> Secure, private farm records
            </span>
            <span>Built for the growing season</span>
          </div>
        </div>
        <div className="auth-copyright">
          © {new Date().getFullYear()} Fieldnote <span>·</span> Farm management
          tracker
        </div>
      </section>
    </main>
  );
}
