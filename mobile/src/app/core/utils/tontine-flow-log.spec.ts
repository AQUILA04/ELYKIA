import { tontineLog, tontineLogError } from './tontine-flow-log';

describe('tontine-flow-log', () => {
  it('writes a tagged trace with the details as JSON', () => {
    const logger = { trace: vi.fn(), error: vi.fn() };

    tontineLog(logger as any, 'commande : début', { total: 15000, forceOffline: false });

    expect(logger.trace).toHaveBeenCalledWith('[TONTINE] commande : début {"total":15000,"forceOffline":false}');
  });

  it('writes errors through the logger error channel', () => {
    const logger = { trace: vi.fn(), error: vi.fn() };
    const failure = new Error('boom');

    tontineLogError(logger as any, 'remise : ÉCHEC', failure, { deliveryId: '5' });

    expect(logger.error).toHaveBeenCalledWith('[TONTINE] remise : ÉCHEC {"deliveryId":"5"}', failure);
  });

  it('never throws, even without logger or with a failing logger or circular details', () => {
    const circular: Record<string, unknown> = {};
    circular['self'] = circular;
    const failing = { trace: () => { throw new Error('disk full'); }, error: () => { throw new Error('disk full'); } };

    expect(() => tontineLog(null, 'x')).not.toThrow();
    expect(() => tontineLog(undefined, 'x')).not.toThrow();
    expect(() => tontineLog(failing as any, 'x', { a: 1 })).not.toThrow();
    expect(() => tontineLogError(failing as any, 'x', new Error('e'))).not.toThrow();
    const logger = { trace: vi.fn(), error: vi.fn() };
    tontineLog(logger as any, 'x', circular);
    expect(logger.trace).toHaveBeenCalledWith('[TONTINE] x (détails illisibles)');
  });

  it('truncates very long details', () => {
    const logger = { trace: vi.fn(), error: vi.fn() };

    tontineLog(logger as any, 'x', { text: 'a'.repeat(2000) });

    const written: string = logger.trace.mock.lastCall![0];
    expect(written.length).toBeLessThan(800);
    expect(written.endsWith('…')).toBe(true);
  });
});
