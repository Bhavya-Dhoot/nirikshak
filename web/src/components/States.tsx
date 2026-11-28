import type { ReactNode } from "react";
import { Banner, Icon } from "./doodle";

export function LoadingState({ label = "Loading" }: { label?: string }) {
  return (
    <div className="state" role="status" aria-live="polite">
      <div className="progress indeterminate"><span /></div>
      {label}
    </div>
  );
}

export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="state">
      <Icon name="pencil" size={30} />
      <strong>{title}</strong>
      {children}
    </div>
  );
}

export function ErrorState({ title = "Could not load this data", error, onRetry }: { title?: string; error: Error; onRetry?: () => void }) {
  return (
    <div className="state error" role="alert">
      <Icon name="flag" size={30} />
      <strong>{title}</strong>
      <p>{error.message}</p>
      {onRetry && <button type="button" className="btn" onClick={onRetry}>Try again</button>}
    </div>
  );
}

export function PageHead({ title, hi, children, actions }: { title: string; hi?: string; children?: ReactNode; actions?: ReactNode }) {
  return (
    <div className="page-head">
      <div>
        <Banner hi={hi}>{title}</Banner>
        {children && <p>{children}</p>}
      </div>
      {actions && <div className="actions">{actions}</div>}
    </div>
  );
}
