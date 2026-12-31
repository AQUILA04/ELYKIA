const SENSITIVE_KEY_PATTERN = /(pin|otp|token|password|secret|authorization|photo|base64|challenge)/i;
const MAX_STRING_LEN = 500;
const MAX_METADATA_KEYS = 25;

export function sanitizeMobileActivityProps(
  props: Record<string, unknown> | null | undefined,
): Record<string, unknown> | null {
  if (!props) {
    return null;
  }
  const out: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(props)) {
    if (Object.keys(out).length >= MAX_METADATA_KEYS) {
      break;
    }
    if (!key || value === undefined || value === null) {
      continue;
    }
    if (SENSITIVE_KEY_PATTERN.test(key)) {
      continue;
    }
    // Reserved top-level fields are mapped separately on the event payload
    if (
      key === 'entityType' ||
      key === 'entityUid' ||
      key === 'message' ||
      key === 'httpStatus' ||
      key === 'screen' ||
      key === 'offline'
    ) {
      continue;
    }
    if (typeof value === 'string') {
      out[key.slice(0, 80)] =
        value.length > MAX_STRING_LEN ? `${value.slice(0, 100)}…[truncated]` : value;
    } else if (typeof value === 'number' || typeof value === 'boolean') {
      out[key.slice(0, 80)] = value;
    }
  }
  return Object.keys(out).length > 0 ? out : null;
}

export function normalizeScreenRoute(url: string | null | undefined): string | null {
  if (!url) {
    return null;
  }
  const withoutQuery = url.split('?')[0].split('#')[0];
  // Replace numeric IDs and UUID segments so screens aggregate cleanly
  return withoutQuery
    .replace(/\/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/gi, '/:uid')
    .replace(/\/\d+/g, '/:id')
    .slice(0, 200);
}
