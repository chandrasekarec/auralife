import { adminRequest } from "./api";

export type FormDraft<T extends Record<string, unknown> = Record<string, unknown>> = {
  formKey: string;
  entityId: string | null;
  payload: T;
  version: number;
  createdAt: string;
  updatedAt: string;
};

type FormDraftResponse<T extends Record<string, unknown>> = {
  draft: FormDraft<T> | null;
};

export function getFormDraft<T extends Record<string, unknown>>(
  formKey: string,
  entityId: string | null,
): Promise<FormDraftResponse<T>> {
  const params = new URLSearchParams({ formKey });
  if (entityId) params.set("entityId", entityId);
  return adminRequest<FormDraftResponse<T>>(`/drafts?${params.toString()}`);
}

export function saveFormDraft<T extends Record<string, unknown>>(
  formKey: string,
  entityId: string | null,
  version: number,
  payload: T,
): Promise<FormDraft<T>> {
  return adminRequest<FormDraft<T>>("/drafts", {
    method: "PUT",
    body: JSON.stringify({ formKey, entityId, version, payload }),
  });
}

export function discardFormDraft(
  formKey: string,
  entityId: string | null,
  version: number,
): Promise<void> {
  const params = new URLSearchParams({ formKey, version: String(version) });
  if (entityId) params.set("entityId", entityId);
  return adminRequest<void>(`/drafts?${params.toString()}`, { method: "DELETE" });
}
