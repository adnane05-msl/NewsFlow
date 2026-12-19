import { useEffect, useRef, type ReactNode } from "react";
import { X } from "lucide-react";
import axios from "axios";
import { errorMessage } from "../api/client";
export function feedback(e: unknown) {
  if (axios.isAxiosError(e)) {
    if (e.response?.status === 409)
      return (
        e.response.data?.message || "Conflit avec une ressource existante."
      );
    const fields = e.response?.data?.validationErrors;
    if (fields) return Object.values(fields).join(" · ");
  }
  return errorMessage(e);
}
export function Modal({
  title,
  children,
  close,
}: {
  title: string;
  children: ReactNode;
  close: () => void;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const el = ref.current!;
    el.showModal();
    return () => el.close();
  }, []);
  return (
    <dialog
      ref={ref}
      aria-label={title}
      onCancel={(e) => {
        e.preventDefault();
        close();
      }}
    >
      <div className="toolbar">
        <h2>{title}</h2>
        <button type="button" aria-label="Fermer" onClick={close}>
          <X size={19} />
        </button>
      </div>
      {children}
    </dialog>
  );
}
export function Confirm({
  text,
  accept,
  cancel,
  busy,
  error,
}: {
  text: string;
  accept: () => void;
  cancel: () => void;
  busy: boolean;
  error?: string;
}) {
  return (
    <Modal title="Confirmer l’action" close={cancel}>
      <p>{text}</p>
      {error && (
        <p className="warning" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button onClick={cancel} disabled={busy}>
          Annuler
        </button>
        <button className="primary danger" onClick={accept} disabled={busy}>
          Confirmer
        </button>
      </div>
    </Modal>
  );
}
