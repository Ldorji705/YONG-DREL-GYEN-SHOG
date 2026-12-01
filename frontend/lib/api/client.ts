export class ApiClientError extends Error {
  constructor(message: string, public readonly status?: number) {
    super(message)
    this.name = 'ApiClientError'
  }
}

type RequestOptions = Omit<RequestInit, 'headers'> & {
  token?: string
  headers?: HeadersInit
}

export async function apiRequest<T>(path: `/api/${string}`, options: RequestOptions = {}): Promise<T> {
  const baseUrl = process.env.NEXT_PUBLIC_API_BASE_URL?.trim()
  if (!baseUrl) throw new ApiClientError('The API service is not configured for this environment.')

  const { token, headers: inputHeaders, ...requestOptions } = options
  const headers = new Headers(inputHeaders)
  headers.set('Accept', 'application/json')
  if (requestOptions.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  if (token) headers.set('Authorization', `Bearer ${token}`)

  let response: Response
  try {
    response = await fetch(new URL(path, baseUrl), {
      ...requestOptions,
      headers,
      credentials: 'include',
      cache: 'no-store',
    })
  } catch {
    throw new ApiClientError('The API service could not be reached.')
  }

  const responseText = await response.text()
  let payload: unknown
  if (responseText) {
    try {
      payload = JSON.parse(responseText)
    } catch {
      payload = responseText
    }
  }

  if (response.status === 401) throw new ApiClientError('Your session has expired. Please sign in again.', 401)
  if (!response.ok) {
    const message = typeof payload === 'object' && payload !== null && 'message' in payload && typeof payload.message === 'string'
      ? payload.message
      : `The API request failed (${response.status}).`
    throw new ApiClientError(message, response.status)
  }

  return payload as T
}

export const isMockDataEnabled = process.env.NEXT_PUBLIC_USE_MOCK_DATA === 'true'
