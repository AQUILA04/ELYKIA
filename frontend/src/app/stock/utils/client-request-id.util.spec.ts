import { createClientRequestId } from './client-request-id.util';

describe('createClientRequestId', () => {
  it('returns a UUID v4', () => {
    const id = createClientRequestId();
    expect(id).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i);
  });

  it('returns distinct values', () => {
    expect(createClientRequestId()).not.toBe(createClientRequestId());
  });
});
