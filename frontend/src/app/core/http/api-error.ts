import { HttpErrorResponse } from '@angular/common/http';

export interface ApiError {
  readonly status: number;
  readonly type: string;
  readonly title: string;
  readonly detail?: string;
  readonly instance?: string;
  readonly code?: string;
  readonly message: string;
}

interface ProblemDetails {
  readonly type?: string;
  readonly title?: string;
  readonly detail?: string;
  readonly instance?: string;
  readonly code?: string;
}

const DEFAULT_PROBLEM_TYPE = 'about:blank';

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function optionalString(value: unknown): string | undefined {
  if (typeof value !== 'string') return undefined;

  const normalized = value.trim();
  return normalized.length > 0 ? normalized : undefined;
}

function readProblemDetails(body: unknown): ProblemDetails {
  if (!isRecord(body)) return {};

  return {
    type: optionalString(body['type']),
    title: optionalString(body['title']),
    detail: optionalString(body['detail']),
    instance: optionalString(body['instance']),
    code: optionalString(body['code']),
  };
}

function fallbackTitle(status: number): string {
  if (status === 0) return 'Network error';
  if (status === 400) return 'Invalid request';
  if (status === 401) return 'Authentication required';
  if (status === 403) return 'Access denied';
  if (status === 404) return 'Resource not found';
  if (status === 409) return 'Conflict';
  if (status >= 500) return 'Server error';
  return 'Request failed';
}

function safeMessage(status: number): string {
  if (status === 0) {
    return 'The API could not be reached. Check your connection and try again.';
  }
  if (status === 400) {
    return 'The request could not be processed. Check the supplied information.';
  }
  if (status === 401) {
    return 'Your session is not authenticated. Sign in and try again.';
  }
  if (status === 403) {
    return 'You do not have permission to perform this action.';
  }
  if (status === 404) {
    return 'The requested resource was not found.';
  }
  if (status === 409) {
    return 'The operation conflicts with the current state. Refresh the data and try again.';
  }
  if (status >= 500) {
    return 'The server could not complete the request. Try again later.';
  }
  return 'The request could not be completed.';
}

/**
 * Converts Angular HTTP failures into a stable client-side error shape.
 * The HTTP response status is authoritative; Problem Details fields are optional.
 * Server-provided detail is retained as metadata, never used as the user-facing message.
 */
export function mapApiError(error: unknown): ApiError {
  // ApiHttpClient already normalizes HttpErrorResponse; preserve that safe shape
  // when a feature component applies the mapper at its own boundary.
  if (
    isRecord(error) &&
    typeof error['status'] === 'number' &&
    typeof error['message'] === 'string' &&
    typeof error['type'] === 'string' &&
    typeof error['title'] === 'string'
  ) {
    return error as unknown as ApiError;
  }

  const status = error instanceof HttpErrorResponse ? error.status : 0;
  const problem = readProblemDetails(
    error instanceof HttpErrorResponse ? error.error : undefined,
  );

  return {
    status,
    type: problem.type ?? DEFAULT_PROBLEM_TYPE,
    title: problem.title ?? fallbackTitle(status),
    ...(problem.detail ? { detail: problem.detail } : {}),
    ...(problem.instance ? { instance: problem.instance } : {}),
    ...(problem.code ? { code: problem.code } : {}),
    message: safeMessage(status),
  };
}
