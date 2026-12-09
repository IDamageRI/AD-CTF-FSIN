import type { PropsWithChildren } from "react";

type Props = PropsWithChildren<{
  compact?: boolean;
  username?: string;
  activeSection?: string;
  navigation?: [string, string][];
  onNavigate?: (section: string) => void;
  onLogout?: () => void;
}>;

export function DashboardShell({ children, compact = false, username, navigation = [], activeSection, onNavigate, onLogout }: Props) {
  return (
    <div className={`app-shell ${compact ? "app-shell-compact" : ""}`}>
      <header className="topbar">
        <a className="brand" href="/">
          <span className="brand-mark">HF</span>
          <span>
            <strong>HarborFlow</strong>
            <small>Maritime Operations</small>
          </span>
        </a>

        {navigation.length > 0 && (
          <nav className="topnav" aria-label="Primary navigation">
            {navigation.map(([section, title]) => (
              <button
                key={section}
                className={section === activeSection ? "nav-active" : ""}
                onClick={() => onNavigate?.(section)}
                type="button"
              >
                {title}
              </button>
            ))}
          </nav>
        )}

        <div className="user-menu">
          {username && <span>{username}</span>}
          {onLogout && <button type="button" onClick={onLogout}>Выйти</button>}
        </div>
      </header>
      <main>{children}</main>
      <footer className="footer">
        <span>HarborFlow Corporate Console</span>
        <span>Private maritime operations workspace</span>
      </footer>
    </div>
  );
}
