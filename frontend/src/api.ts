export class ApiError extends Error {
  constructor(message: string, readonly status: number) { super(message); }
}

export async function api<T>(path: string, method = 'GET', payload?: unknown, queueScope?: string, timeout = 18000): Promise<T> {
  const headers = new Headers();
  if (payload !== undefined) headers.set('Content-Type', 'application/json');
  if (queueScope) headers.set('X-Kadai-Queue-Scope', queueScope);
  const response = await fetch('/api' + path, {
    method, credentials: 'same-origin', signal: AbortSignal.timeout(timeout),
    headers,
    body: payload === undefined ? undefined : JSON.stringify(payload),
  });
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    const detail = typeof body.detail === 'string' ? body.detail : body.detail?.[0]?.msg;
    throw new ApiError(detail || 'The server could not complete the request. Try again.', response.status);
  }
  return response.json() as Promise<T>;
}

export function errorMessage(error: unknown) {
  if (error instanceof DOMException && error.name === 'TimeoutError') return 'The server took too long to respond. Try again.';
  if (error instanceof TypeError) return 'The network is unavailable. Check your connection and try again.';
  return error instanceof Error ? error.message : 'Something went wrong. Try again.';
}
