import { useEffect, useState } from 'react';
import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';

function orderMessages(messages) {
  const sorted = [...messages].sort((a, b) =>
    new Date(a.createdAt).getTime() -
    new Date(b.createdAt).getTime()
  );

  // Ensure the customer message appears before its
  // corresponding assistant reply when timestamps match.
  for (let index = 0; index < sorted.length; index++) {
    const reply = sorted[index];

    if (reply.role !== 'ASSISTANT') continue;

    const customerIndex = sorted.findIndex((message, position) =>
      position > index &&
      message.messageId === reply.messageId &&
      message.createdAt === reply.createdAt &&
      ['USER', 'CUSTOMER'].includes(message.role)
    );

    if (customerIndex !== -1) {
      const [customer] = sorted.splice(customerIndex, 1);
      sorted.splice(index, 0, customer);
    }
  }

  return sorted;
}

export default function useConversation(conversationId) {
  const { apiKey, logout } = useAuth();

  const [result, setResult] = useState(null);
  const [refreshVersion, setRefreshVersion] = useState(0);

  const refresh = () => {
    setRefreshVersion(value => value + 1);
  };

  useEffect(() => {
    if (!conversationId || !apiKey) return;

    let active = true;
    let controller;
    let inFlight = false;

    async function loadConversation() {
      if (inFlight) return;

      inFlight = true;
      controller = new AbortController();

      try {
        const data = await opsApi.getConversation(
          apiKey,
          conversationId,
          controller.signal
        );

        if (active) {
          setResult({
            id: conversationId,
            data: {
              ...data,
              messages: orderMessages(data.messages || []),
            },
            error: '',
            updatedAt: new Date(),
          });
        }
      } catch (error) {
        if (!active || error.name === 'AbortError') return;

        if (error.status === 401) {
          logout();
          return;
        }

        setResult(previous => ({
          id: conversationId,
          data: previous?.id === conversationId
            ? previous.data
            : null,
          error: error.message || 'Unable to load conversation.',
          updatedAt: previous?.id === conversationId
            ? previous.updatedAt
            : null,
        }));
      } finally {
        inFlight = false;
      }
    }

    loadConversation();

    const timer = window.setInterval(loadConversation, 5000);

    return () => {
      active = false;
      controller?.abort();
      window.clearInterval(timer);
    };
  }, [apiKey, conversationId, refreshVersion, logout]);

  const current = result?.id === conversationId
    ? result
    : null;

  return {
    conversation: current?.data || null,
    loading: Boolean(conversationId && !current),
    error: current?.error || '',
    updatedAt: current?.updatedAt || null,
    refresh,
  };
}