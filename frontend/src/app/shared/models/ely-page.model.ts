export interface ElyPageMetadata {
  size: number;
  number: number;
  totalElements: number;
  totalPages: number;
}

export interface ElyPage<T> {
  content: T[];
  page: ElyPageMetadata;
}

export function emptyElyPage<T>(size = 20): ElyPage<T> {
  return {
    content: [],
    page: { size, number: 0, totalElements: 0, totalPages: 0 },
  };
}
