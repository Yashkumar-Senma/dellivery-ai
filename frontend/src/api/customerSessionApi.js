async function sessionRequest(apiKey, conversationId, method) {
  if (!apiKey || !conversationId) {
    throw new Error('Operator credentials and conversation are required.');
  }

  const response = await fetch(
    `/api/ops/conversations/${encodeURIComponent(conversationId)}/customer-session`,
    {
      method,
      cache: 'no-store',
      credentials: 'omit',
      redirect: 'error',
      referrerPolicy: 'no-referrer',
      headers: {
        Authorization: `Bearer ${apiKey}`,
        Accept: 'application/json',
      },
    }
  );

  if (!response.ok) {
    const errors = {
      401: 'Please sign in again.',
      403: 'Access denied.',
      404: 'Conversation not found.',
      409: 'This conversation is unavailable or closed.',
      429: 'Too many requests. Please wait.',
      503: 'Customer chat is temporarily unavailable.',
    };

    throw new Error(
      errors[response.status] || 'Unable to manage customer link.'
    );
  }

  if (response.status === 204) return null;

  return response.json();
}

export const customerSessionApi = {
  create(apiKey, conversationId) {
    return sessionRequest(apiKey, conversationId, 'POST');
  },

  revoke(apiKey, conversationId) {
    return sessionRequest(apiKey, conversationId, 'DELETE');
  },

  buildLink(token) {
    if (!/^[A-Za-z0-9_-]{43}$/.test(token)) {
      throw new Error('Invalid customer session token.');
    }

    const url = new URL(window.location.href);

    url.search = '';
    url.hash = `/chat?token=${encodeURIComponent(token)}`;

    return url.toString();
  },
};