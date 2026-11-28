import { ApiProblem } from '../models/api.models';

/** Best human-readable message for anything thrown by the HTTP layer. */
export function problemMessage(err: unknown, fallback = 'Something went wrong. Please try again.'): string {
  const p = err as Partial<ApiProblem> | null;
  return p && typeof p.message === 'string' && p.message ? p.message : fallback;
}

export function fieldErrors(err: unknown): Record<string, string> {
  const p = err as Partial<ApiProblem> | null;
  return (p && p.fieldErrors) || {};
}
