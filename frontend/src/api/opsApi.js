const BASE_URL = '/api/ops';

export class ApiError extends Error {
  constructor(message, status) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

async function request(path, apiKey, options = {}) {
  if (!apiKey) {
    throw new ApiError('Authentication is required.', 401);
  }

  const { headers, ...rest } = options;

  let response;

  try {
    response = await fetch(`${BASE_URL}${path}`, {
      ...rest,
      cache: 'no-store',
      headers: {
        ...headers,
        Accept: 'application/json',
        Authorization: `Bearer ${apiKey}`,
      },
    });
  } catch (error) {
    if (error.name === 'AbortError') throw error;

    throw new ApiError(
      'Unable to connect to the backend. Please try again.',
      0
    );
  }

  if (!response.ok) {
    const messages = {
      400: 'Invalid request.',
      401: 'Invalid credentials or inactive tenant.',
      403: 'Access denied.',
      404: 'Requested resource was not found.',
      409: 'This action is not allowed in the current state.',
      429: 'Too many requests. Please try again shortly.',
      500: 'An unexpected server error occurred.',
      503: 'The service is temporarily unavailable.',
    };

    throw new ApiError(
      messages[response.status] || 'Request failed.',
      response.status
    );
  }

  if (response.status === 204) return null;

  return response.json();
}

export const opsApi = {
  getSummary(apiKey, signal) {
    return request('/summary', apiKey, { signal });
  },

  getCases(apiKey, {
    page = 0,
    size = 20,
    reasonCode = '',
    signal,
  } = {}) {
    const params = new URLSearchParams({
      page: String(page),
      size: String(size),
    });

    if (reasonCode) {
      params.set('reasonCode', reasonCode);
    }

    return request(`/cases?${params}`, apiKey, { signal });
  },

  getCase(apiKey, caseId, signal) {
    return request(
      `/cases/${encodeURIComponent(caseId)}`,
      apiKey,
      { signal }
    );
  },

  getTimeline(apiKey, caseId, signal) {
    return request(
      `/cases/${encodeURIComponent(caseId)}/timeline`,
      apiKey,
      { signal }
    );
  },

  getAnalytics(apiKey, signal) {
    return request('/analytics', apiKey, { signal });
  },

  getConversation(apiKey, conversationId, signal) {
    return request(
      `/conversations/${encodeURIComponent(conversationId)}`,
      apiKey,
      { signal }
    );
  },

  activateTakeover(apiKey, conversationId) {
    return request(
      `/conversations/${encodeURIComponent(conversationId)}/takeover`,
      apiKey,
      { method: 'POST' }
    );
  },

  releaseTakeover(apiKey, conversationId) {
    return request(
      `/conversations/${encodeURIComponent(conversationId)}/release`,
      apiKey,
      { method: 'POST' }
    );
  },
};