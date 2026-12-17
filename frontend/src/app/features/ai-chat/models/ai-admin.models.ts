export interface FrequentQuestion {
  question: string;
  count: number;
}

export interface RejectedSqlEntry {
  question: string;
  sql?: string;
  error?: string;
  username?: string;
  createdAt: string;
}

export interface AiAdminStats {
  periodDays: number;
  frequentQuestions: FrequentQuestion[];
  rejectedSql: RejectedSqlEntry[];
  intentDistribution: Record<string, number>;
  averageDataLatencyMs: number;
  totalPromptTokens?: number;
  totalCompletionTokens?: number;
  totalTokens?: number;
  totalEstimatedCostUsd?: number;
  activeProvider?: string;
  activeModel?: string;
}

export interface AiProviderConfig {
  provider: string;
  displayName: string;
  enabled: boolean;
  active: boolean;
  ready: boolean;
  model: string;
  baseUrl?: string | null;
  apiKeyConfigured: boolean;
  apiKeyMasked?: string | null;
  projectId?: string | null;
  location?: string | null;
  updatedAt?: string;
  updatedBy?: string | null;
}

export interface AiProviderConfigUpdateRequest {
  model: string;
  enabled: boolean;
  baseUrl?: string | null;
  apiKey?: string | null;
  clearApiKey?: boolean;
  projectId?: string | null;
  location?: string | null;
}
