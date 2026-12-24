const BASE_URL = '/api/customer/chat';

async function request(path, token, options = {}) {
  if (!token || !/^[A-Za-z0-9_-]{43}$/.test(token)) {
    throw Object.assign(
      new Error('Invalid customer chat link.'),
      { status: 401 }
    );
  }

  const response = await fetch(`${BASE_URL}${path}`, {
    ...options,
    cache: 'no-store',
    credentials: 'omit',
    redirect: 'error',
    referrerPolicy: 'no-referrer',
    headers: {
      ...options.headers,
      Accept: 'application/json',
      Authorization: `Bearer ${token}`,
    },
  });

  if (!response.ok) {
    const messages = {
      400: 'Please enter a valid message.',
      401: 'Your chat link is invalid or has expired.',
      403: 'Access denied.',
      404: 'Customer chat is unavailable.',
      409: 'This conversation is unavailable.',
      429: 'Too many messages. Please wait.',
      503: 'Service temporarily unavailable. Please retry.',
    };

    throw Object.assign(
      new Error(messages[response.status] || 'Unable to connect.'),
      { status: response.status }
    );
  }

  return response.json();
}

export const customerApi = {
  getChat(token, signal) {
    return request('', token, { signal });
  },

  sendMessage(token, messageId, text, signal) {
    return request('/messages', token, {
      method: 'POST',
      signal,
      headers: {
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ messageId, text }),
    });
  },
};