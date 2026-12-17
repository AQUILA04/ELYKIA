# Plan d'étude et d'amélioration d'Elykia IA (Spring AI 2.1 & Spring Boot 4.2)

## 1. Contexte et objectif

Bien que le backend soit déjà passé sur **Java 25**, **Spring Boot 4.2.0** et **Spring AI 2.1.0** ([`backend/pom.xml`](file:///home/antigravity/AQUILA04/ELYKIA/backend/pom.xml#L8-L31)), le module **Elykia IA** (`com.optimize.elykia.ai`, module Modulith `CLOSED`) a conservé son architecture conçue pour **Spring AI 1** : seul le BOM et quelques imports (`google-genai`, `tools.jackson`) ont été adaptés.

L'objectif de ce plan est de :
1. **Corriger les régressions et failles de sécurité critiques** héritées de la migration (variables `docker-compose`, isolation multi-agences, validation SQL, rétention de connexion JDBC pendant les appels LLM).
2. **Tirer pleinement parti de Spring AI 2.1.0 et Spring Boot 4.2.0** (Session Memory, `ToolCallingAdvisor`, advisors récursifs, `RetrievalAugmentationAdvisor`, résilience native `@Retryable`/`@ConcurrencyLimit`, observabilité Micrometer/OTel, streaming SSE, Virtual Threads).
3. **Réduire drastiquement le coût en tokens et la latence**, tout en modernisant le frontend `ai-chat` en composants standalone Angular 21.

---

## 2. Diagnostic détaillé de l'implémentation actuelle

### 2.1 Architecture actuelle vs Architecture cible

```mermaid
flowchart LR
    subgraph Avant["Actuel (hérité Spring AI 1)"]
        U1[Frontend NgModule<br/>POST bloquant] --> C1[AiChatController]
        C1 --> O1["AiOrchestratorService<br/>(@Transactional sur tout le flux!)"]
        O1 --> IC[IntentClassifier<br/>regex + 1 appel LLM texte]
        IC -->|HOW_TO| RAG1[UserGuideRagService<br/>keywordSearch / HashMap Ollama]
        IC -->|DATA| SQL1[SqlGenerationService<br/>208 Ko schéma à chaque appel]
        SQL1 --> VAL1[SqlValidator + SqlRowLevelFilter<br/>contains / indexOf]
        VAL1 --> EX1[SqlExecutionService<br/>mute JdbcTemplate singleton]
        EX1 -->|erreur x2| SQL1
        EX1 --> FMT1[formatDataAnswer<br/>500 lignes brutes au LLM]
        IC -.->|ResilientChatModel<br/>Thread.sleep + Google only| LLM1[(LLM)]
        SQL1 -.-> LLM1
        FMT1 -.-> LLM1
    end
```

```mermaid
flowchart LR
    subgraph Apres["Cible (Spring AI 2.1 + Spring Boot 4.2)"]
        U2[Frontend Standalone<br/>SSE streaming] --> C2[AiChatController<br/>/chat & /chat/stream]
        C2 --> O2[AiOrchestratorService<br/>transactions courtes]
        O2 --> CC["ChatClient (chaîne d'Advisors)"]
        subgraph Advisors["ChatClient Advisors Spring AI 2.1"]
            A1[SafeGuard / Injection Guard]
            A2["SessionAdvisors<br/>(mémoire + compaction)"]
            A3["ToolCallingAdvisor<br/>(boucle autonome)"]
            A4[Observability OTel]
        end
        CC --> Advisors
        A3 -->|ToolContext sécurisé| T1[searchUserGuide<br/>RAG modulaire + filtre rôle]
        A3 -->|ToolContext sécurisé| T2[inspectSchema<br/>pruning par domaine]
        A3 -->|ToolContext sécurisé| T3[executeReadOnlySql<br/>AST + RLS agence/collector + RO]
        A3 -->|ToolContext sécurisé| T4[Outils métier KPI<br/>via ports SPI Modulith]
        CC --> R2["@Retryable + @ConcurrencyLimit<br/>(multi-provider + jitter)"]
        R2 --> LLM2[(LLM + Prompt Caching)]
    end
```

### 2.2 Constats vérifiés dans le dépôt

| # | Catégorie | Sévérité | Constat précis dans le code |
|---|---|---|---|
| 1 | Config / Déploiement | **Critique (P0)** | [`deploy/docker-compose.prod.yml`](file:///home/antigravity/AQUILA04/ELYKIA/deploy/docker-compose.prod.yml#L97-L108) (et `test.yml`) passent encore les variables Spring AI 1 **`SPRING_AI_MODEL_CHAT=vertexai`**, **`SPRING_AI_VERTEX_AI_GEMINI_CHAT_OPTIONS_MODEL`** et **`SPRING_AI_VERTEX_AI_GEMINI_API_ENDPOINT`**, alors que le POM utilise `spring-ai-starter-model-google-genai`. Le modèle configuré (`gemini-3.8-flash`) est ignoré au profit du défaut `gemini-2.5-flash` de [`application.yml`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/application.yml#L51). |
| 2 | Config / API | **Moyen (P0)** | `application.yml` garde `spring.ai.anthropic.chat.options.temperature` (déprécié et ignoré avec `WARN` par Spring AI 2.1 / Anthropic SDK 3.x). `AiHealthController` affiche `elykia.ai.model` qui n'est pas relié au modèle Spring AI réel. |
| 3 | Sécurité / Multi-agences | **Critique (P0)** | [`AiUserContextBuilder`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiUserContextBuilder.java#L21-L32) et [`SqlRowLevelFilter`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SqlRowLevelFilter.java#L21-L37) **n'appliquent aucun filtre `agency_id`** (`AgencyContext.getCurrentAgencyId()`). Un utilisateur terrain d'une agence peut lire les données d'une autre agence. |
| 4 | Sécurité / RLS SQL | **Critique (P0)** | `SqlRowLevelFilter.injectRowLevelFilter()` utilise `lower.contains(table)` et `indexOf(" where ")` sans AST : contournable par `OR` non parenthésé (`WHERE collector='x' AND a=1 OR b=2`), CTE `WITH`, sous-requêtes ou `UNION`. |
| 5 | Sécurité / Validation & JDBC | **Critique (P0)** | [`SqlValidator`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SqlValidator.java#L38-L43) fait `lower.contains(forbidden)` (faux positifs sur `created_at`/`updated_at` qui contiennent `create`/`update`). `LIMIT 999999` n'est pas plafonné. [`SqlExecutionService`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SqlExecutionService.java#L26) **mute le singleton `JdbcTemplate.setQueryTimeout()`** (non thread-safe, impacte toute l'app) et n'exécute pas en transaction `READ ONLY`. |
| 6 | Sécurité / Données sensibles | **Critique (P0)** | [`schema-catalog.json`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/ai/schema-catalog.json) expose **136 tables + 1 vue**, dont `staff_member`, `staff_contract`, `staff_contract_amendment`, `staff_document`, `staff_change_history`, `staff_alert_log` sans contrôle de permission RH. De plus, [`sql-examples.json`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/ai/sql-examples.json#L58-L64) enseigne encore des modèles legacy dépréciés (`articles.quantity`, `stock_request`, `collector`). |
| 7 | Performance / Pool DB | **Critique (P0)** | [`AiOrchestratorService.process()`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiOrchestratorService.java#L44) est annoté `@Transactional` sur l'ensemble du traitement : une connexion HikariCP reste verrouillée pendant **1 à 5 appels HTTP LLM** (5 à 30+ s). |
| 8 | Sécurité / RAG | **Élevé (P1)** | `user-guide-index.json` (430 chunks, 547 Ko) contient le champ `roles` (`admin`, `manager`, `commercial`, `storekeeper`, `recovery_manager`, `client`, `customer`), mais [`UserGuideRagService`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/UserGuideRagService.java#L55-L66) **l'ignore** et `AiUserContext.roles` est toujours vide (`Collections.emptySet()`). |
| 9 | Coût / Latence | **Élevé (P1)** | `schema-catalog.json` pèse **208 Ko** (~50–60k tokens). `SchemaCatalogService.getCatalogForPrompt()` l'injecte en entier dans `generateSql()` **et** à chaque `fixSql()` (jusqu'à ~180k tokens d'entrée par question). |
| 10 | UX / Mémoire | **Élevé (P1)** | **Aucune mémoire conversationnelle** : [`AiConversationService.getRecentMessages()`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiConversationService.java#L79) existe mais n'est **jamais appelé**. Impossible de poser une question de suivi (« et le mois dernier ? »). |
| 11 | UX / Streaming | **Élevé (P1)** | Aucun streaming SSE : l'utilisateur attend 10–30 s un `POST` synchrone bloquant. |
| 12 | Résilience | **Élevé (P1)** | [`ResilientChatModel`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/infrastructure/llm/ResilientChatModel.java#L6) bloque avec `Thread.sleep`, sans jitter, sans limite de concurrence, uniquement sur `com.google.genai.errors.ApiException` (ignore OpenAI/Anthropic/Ollama/DeepSeek), et **ne couvre pas `stream()`**. |
| 13 | RAG / Embeddings | **Moyen (P2)** | [`GuideVectorSearch`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/GuideVectorSearch.java#L23) est une `ConcurrentHashMap` volatile, liée exclusivement à `ollamaEmbeddingModel`, qui ré-indexe 430 chunks 1 par 1 au démarrage. En prod (Gemini), la recherche retombe sur un `keywordSearch` naïf par `.contains()`. |
| 14 | Observabilité / Coûts | **Moyen (P1)** | `AiQueryLog` et `AiMetricsService` ne tracent ni les tokens (`prompt`/`completion`), ni le coût, ni le modèle/provider, ni les spans OpenTelemetry Spring AI. |
| 15 | Frontend | **Moyen (P1)** | [`ai-chat.module.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/features/ai-chat/ai-chat.module.ts) est encore un `NgModule` (`standalone: false`). [`AiChatPageComponent.loadHealth()`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/features/ai-chat/pages/ai-chat-page/ai-chat-page.component.ts#L85) contient `this.showSql = health.provider !== 'openai';` au lieu d'un flag retourné par le backend. En cas d'erreur, le message utilisateur est effacé de l'écran. |
| 16 | Gouvernance | **Faible (P3)** | `AiRateLimiter` est en mémoire (perdu au redémarrage), utilise `System.currentTimeMillis()` (hors `Clock`) et renvoie une erreur 400 (`CustomValidationException`) au lieu de HTTP `429`. `elykia.ai.conversation.retention-days=90` n'a aucun scheduler de purge. |

---

## 3. Points de décision / Validation utilisateur requise

> [!IMPORTANT]
> Les améliorations sont découpées en **6 lots incrémentaux (Lots 0 à 5)**. Avant de démarrer l'implémentation, merci de confirmer :
> 1. **Périmètre immédiat** : souhaitez-vous exécuter tous les lots en séquence, ou commencer par un premier incrément **Lot 0 + Lot 1** (sécurité, config prod, résilience, observabilité, schema pruning) puis **Lot 2** (mémoire + streaming SSE) ?
> 2. **Stockage vectoriel RAG (Lot 4)** :
>    - **Option A (Recommandée à terme)** : basculer l'image Postgres de `postgres:15` vers `pgvector/pgvector:pg15` (compatible 100 % avec les données existantes, zéro conteneur supplémentaire) et utiliser `spring-ai-starter-vector-store-pgvector` + recherche hybride (BM25 `tsvector` + cosinus).
>    - **Option B (Zéro changement d'infra)** : garder `postgres:15` et utiliser `SimpleVectorStore` (ou un fichier pré-calculé d'embeddings au build/volume) + recherche plein texte `tsvector` côté Postgres.
> 3. **Mémoire conversationnelle (Lot 2)** :
>    - **Option A (Recommandée)** : utiliser **Session Memory** de Spring AI 2.1 (`spring-ai-starter-model-session-jdbc`, tables dédiées gérées par Flyway) pour le contexte LLM + compaction automatique, tout en conservant `ai_conversation`/`ai_message` comme historique UI enrichi (métadonnées SQL, tableaux, sources).
>    - **Option B** : implémenter un `SessionRepository` Spring AI 2.1 custom adossé directement à `ai_conversation`/`ai_message`.
> 4. **Provider d'embeddings (Lot 4)** : activer `spring-ai-starter-model-google-genai-embedding` (même compte Vertex AI / clé Gemini que le chat en prod) avec fallback Ollama en dev local ?
> 5. **Fournisseurs LLM embarqués** : les 5 starters (`ollama`, `anthropic`, `openai`, `google-genai`, `deepseek`) sont-ils tous nécessaires dans le JAR, ou souhaitez-vous conserver uniquement `google-genai` (+ `ollama` dev / profil Maven optionnel) ?

> [!WARNING]
> **Règle d'isolation et de sécurité** : en Lot 0, les tables `staff_*` (RH/contrats/documents) seront masquées du catalogue IA sauf si l'utilisateur possède les permissions RH/paie/admin correspondantes. Les tables `ai_*`, `users`, `oauth2_*`, `refresh_token` resteront strictement exclues.

---

## 4. Changements proposés (par lot)

### Lot 0 — Correctifs critiques Config, Sécurité & Pool JDBC (P0)

**Objectif** : rendre Elykia IA sûr en production multi-agences et aligné avec Spring AI 2.1 sans changer encore l'architecture fonctionnelle.

#### [MODIFY] [`deploy/docker-compose.prod.yml`](file:///home/antigravity/AQUILA04/ELYKIA/deploy/docker-compose.prod.yml) & [`deploy/docker-compose.test.yml`](file:///home/antigravity/AQUILA04/ELYKIA/deploy/docker-compose.test.yml)
- Remplacer les variables Spring AI 1 `SPRING_AI_MODEL_CHAT=vertexai`, `SPRING_AI_VERTEX_AI_GEMINI_CHAT_OPTIONS_MODEL`, `SPRING_AI_VERTEX_AI_GEMINI_API_ENDPOINT` par les variables `google-genai` (`SPRING_AI_GOOGLE_GENAI_CHAT_OPTIONS_MODEL`, `SPRING_AI_GOOGLE_GENAI_PROJECT_ID`, `SPRING_AI_GOOGLE_GENAI_LOCATION`).
- Vérifier et documenter les options `JAVA_TOOL_OPTIONS` (le SDK `google-genai` utilise HTTP/REST au lieu de gRPC Netty).

#### [MODIFY] [`backend/src/main/resources/application.yml`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/application.yml)
- Retirer `spring.ai.anthropic.chat.options.temperature` (déprécié en Spring AI 2.1 / Anthropic SDK 3.x).
- Aligner le binding du modèle par défaut `spring.ai.google.genai.chat.options.model: ${ELYKIA_AI_MODEL:gemini-2.5-flash}` (et équivalents) afin que `elykia.ai.model` et Spring AI restent synchronisés.

#### [MODIFY] [`AiHealthController.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/web/AiHealthController.java) & [`AiProperties.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/infrastructure/config/AiProperties.java)
- Retourner `exposeSql: aiProperties.getSql().isExposeSqlToUser()` et le vrai modèle actif (lu depuis `ChatModel.getOptions().getModel()`).
- Aligner `/schema/domains` sur les domaines réels filtrés par permissions.

#### [MODIFY] [`AiOrchestratorService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiOrchestratorService.java)
- Retirer `@Transactional` de `process()`.
- Ne plus ouvrir de transaction autour des appels LLM : chaque `appendMessage()` et `queryLogService.log*()` gère sa propre transaction courte.

#### [MODIFY] [`SqlExecutionService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SqlExecutionService.java)
- Remplacer la mutation de `JdbcTemplate.setQueryTimeout(...)` par un `JdbcTemplate` dédié (ou `JdbcClient` + `Statement.setQueryTimeout` dans une `DataSource` / `TransactionTemplate` configurée en `readOnly = true`).
- Ajouter `SET LOCAL default_transaction_read_only = on` et `SET LOCAL statement_timeout = '<ms>'` à l'intérieur de la transaction `READ ONLY` pour une défense en profondeur côté PostgreSQL.

#### [MODIFY] [`SqlValidator.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SqlValidator.java)
- Remplacer la vérification naïve `lower.contains(forbidden)` (faux positifs `created_at`/`updated_at`) par une inspection **AST JSqlParser 5.4** :
  - Autoriser uniquement `Select` (y compris `PlainSelect`, `SetOperationList` de `SELECT`, CTE `WithItem` lecture seule).
  - Bloquer les fonctions PostgreSQL dangereuses (`pg_sleep`, `pg_read_file`, `pg_ls_dir`, `dblink*`, `lo_*`, `query_to_xml`, `pg_terminate_backend`, etc.) via un `ExpressionVisitorAdapter`.
  - Vérifier toutes les tables (y compris dans les sous-requêtes et CTE, en excluant les noms de CTE locaux) contre la whitelist filtrée par permissions de l'utilisateur.
  - Plafonner `LIMIT` à `aiProperties.getSql().getMaxRows()` (au lieu de laisser passer `LIMIT 999999`).

#### [MODIFY] [`AiUserContext.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/domain/AiUserContext.java), [`AiUserContextBuilder.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiUserContextBuilder.java) & [`SqlRowLevelFilter.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SqlRowLevelFilter.java)
- Hydrater `AiUserContext` avec `agencyId` (via `AgencyContext.getCurrentAgencyId()`), `agencyScoped` (selon le profil/rôle), `profil` exact, et `roles` (permissions réelles de `UserDetailsImpl.getAuthorities()`).
- Injecter `Clock` au lieu de `LocalDate.now()`.
- Réécrire `SqlRowLevelFilter` via **AST JSqlParser 5.4** :
  - Pour chaque `PlainSelect` (requête principale, sous-requêtes, CTE, branches d'`UNION`), identifier les tables présentes et leurs alias.
  - Appliquer le filtre `(existingWhere) AND alias.agency_id = :agencyId` (si `agencyScoped` et que la table possède `agency_id`) et `(existingWhere) AND alias.commercial_username = :username` (si `collectorScoped`, en supportant la colonne configurée dans le catalogue).
  - Parenthéser systématiquement la clause `WHERE` existante pour bloquer le contournement par `OR`.

#### [MODIFY] [`SchemaCatalogService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SchemaCatalogService.java), [`schema-catalog.json`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/ai/schema-catalog.json) & [`sql-examples.json`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/ai/sql-examples.json)
- Pré-calculer et mettre en cache en mémoire la map `tablesWithRowLevelFilter()` et `tablesWithAgencyFilter()` (ne plus re-parser le JSON à chaque requête).
- Associer un champ `requiredPermission` (ou `sensitivity`) aux tables sensibles (`staff_*`, etc.) et filtrer le catalogue selon `AiUserContext`.
- Mettre à jour `sql-examples.json` pour remplacer les requêtes legacy (`articles.quantity`, `stock_request`, `collector`) par les modèles canoniques (`warehouse_stock_position`, `commercial_stock_request`, `commercial_stock_position`, `commercial_username`).

---

### Lot 1 — Résilience native Boot 4.2, Observabilité, Structured Output & Schema Pruning (P1)

**Objectif** : fiabiliser les appels LLM multi-providers, rendre les coûts visibles, et diviser par ~5 la consommation de tokens d'entrée.

#### [MODIFY] [`AiConfiguration.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/infrastructure/config/AiConfiguration.java) & [`ResilientChatModel.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/infrastructure/llm/ResilientChatModel.java)
- Activer `@EnableResilientMethods` (Spring Framework 7 / Boot 4.2) dans `AiConfiguration`.
- Remplacer la boucle manuelle `Thread.sleep` par `RetryTemplate` / `@Retryable` (backoff exponentiel + jitter) et `@ConcurrencyLimit` (ex. 10 appels LLM concurrents max) pour protéger les quotas API et éviter l'effet *thundering herd*.
- Étendre la détection des erreurs transitoires à **tous** les providers (`TransientAiException`, HTTP 429/503/504, `ApiException` Google GenAI, `ResourceAccessException`) et appliquer un retry Reactor (`.retryWhen(...)`) sur `stream()`.

#### [MODIFY] [`IntentClassifier.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/IntentClassifier.java) & [`AiIntent.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/domain/AiIntent.java)
- Exploiter le **Structured Output** natif de Spring AI 2.1 (`ChatClient.call().entity(IntentDecision.class)`) :
  ```java
  public record IntentDecision(
      AiIntent intent, // DATA, HOW_TO, OUT_OF_SCOPE, CLARIFICATION
      List<String> domains,
      String clarificationQuestion
  ) {}
  ```
- Intégrer `StructuredOutputValidationAdvisor` pour réessayer automatiquement si la sortie JSON ne correspond pas au schéma.

#### [MODIFY] [`SchemaCatalogService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SchemaCatalogService.java) & [`SqlGenerationService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/SqlGenerationService.java)
- **Schema Pruning** : au lieu d'injecter les 136 tables (208 Ko), regrouper les tables par domaine métier (`sale`, `tontine`, `stock`, `finance`, `client`, `reporting`, `organization`, `carnet`) et ne sérialiser que les **8–15 tables** pertinentes (domaines identifiés + scoring par mots-clés/synonymes + tables liées par clés étrangères à 1 saut).
- Séparer le bloc système **statique** (règles PostgreSQL + schéma du domaine) du bloc **dynamique** (date, utilisateur, exemples) afin de maximiser le **Prompt Caching** (Gemini / Anthropic).
- Dans `formatDataAnswer()`, tronquer l'échantillon envoyé au LLM (ex. top 20 lignes + métadonnées agrégées `rowCount`, totaux) au lieu de lui envoyer 500 lignes brutes.

#### [NEW] Migration Flyway `V122__ai_query_log_tokens_and_cost.sql` (vérifier dernier numéro libre au moment de l'exécution)
- Ajouter `provider`, `model`, `prompt_tokens`, `completion_tokens`, `total_tokens`, `estimated_cost_usd` à `ai_query_log`.

#### [MODIFY] [`AiMetricsService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiMetricsService.java), [`AiQueryLogService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiQueryLogService.java) & [`AiAdminStatsService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiAdminStatsService.java)
- Récupérer `ChatResponse.getMetadata().getUsage()` et enregistrer tokens + modèle + provider.
- Activer les métriques/traces natives Spring AI (`spring.ai.chat.observations.*` dans `application.yml`, avec `include-prompt=false` et `include-completion=false` en prod pour ne pas fuiter de PII dans OTel).

---

### Lot 2 — Mémoire conversationnelle (Session Memory), Streaming SSE & Frontend Standalone (P1)

**Objectif** : transformer Elykia IA en véritable assistant conversationnel fluide et moderne.

#### [MODIFY] [`backend/pom.xml`](file:///home/antigravity/AQUILA04/ELYKIA/backend/pom.xml) & [`AiConfiguration.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/infrastructure/config/AiConfiguration.java)
- Ajouter `spring-ai-starter-model-session-jdbc` (nouvelle API **Session Memory** de Spring AI 2.1 remplaçant `ChatMemory` déprécié).
- Configurer `SessionAdvisors.builder(sessionService)` sur le `ChatClient` avec fenêtre + compaction automatique (et `spring.ai.session.jdbc.initialize-schema=never` — schéma géré via Flyway).
- Passer `SessionAdvisors.session(conversationId.toString())` à chaque appel.

#### [MODIFY] [`AiChatController.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/web/AiChatController.java) & [`AiOrchestratorService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiOrchestratorService.java)
- Conserver `POST /api/v1/ai/chat` (rétrocompatibilité).
- Ajouter `POST /api/v1/ai/chat/stream` retournant un `SseEmitter` (exécuté sur un **Virtual Thread Java 25** avec propagation du `SecurityContext` et d'`AgencyContext`) émettant des événements SSE :
  - `status` : `{ "step": "CLASSIFYING" | "QUERYING_DATA" | "SEARCHING_GUIDE" | "FORMATTING" }`
  - `data` : `{ "columns": [...], "preview": [...], "rowCount": ..., "sql": ... }`
  - `sources` : `[{ "title": "...", "url": "..." }]`
  - `token` : `{ "text": "..." }` (streamé via `ChatClient.stream()`)
  - `done` : `{ "conversationId": "...", "intent": "...", "messageId": "..." }`
  - `error` : `{ "code": "...", "message": "..." }`

#### [MODIFY] [`frontend/src/app/features/ai-chat/`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/features/ai-chat/)
- Migrer les 5 composants (`AiChatPageComponent`, `ConversationSidebarComponent`, `ChatMessageListComponent`, `ChatInputComponent`, `AiAdminStatsComponent`) en **standalone Angular 21** avec control flow natif (`@if`/`@for`/`@switch`).
- Remplacer `ai-chat.module.ts` + `ai-chat-routing.module.ts` par `ai-chat.routes.ts` (raccordé dans `app.routes.ts`).
- Implémenter la consommation SSE dans [`ai-chat.service.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/features/ai-chat/services/ai-chat.service.ts) via `fetch` + `ReadableStream` (permettant le header `Authorization: Bearer ...` et l'annulation via `AbortController`).
- Remplacer `this.showSql = health.provider !== 'openai'` par `this.showSql = Boolean(health.exposeSql)`.
- Conserver le message utilisateur affiché (avec état d'erreur / bouton « Réessayer ») au lieu de le supprimer en cas d'échec réseau.
- Ajouter un bouton « Arrêter la génération » et un indicateur d'étape en cours.

---

### Lot 3 — Architecture agentique Spring AI 2.1 (`ToolCallingAdvisor` & Advisors récursifs) (P2)

**Objectif** : remplacer l'orchestration rigide `Intent -> SQL -> Format` par un `ChatClient` capable de combiner aide + données (questions hybrides), de s'auto-corriger et d'utiliser des outils métier fiables.

#### [NEW] `backend/src/main/java/com/optimize/elykia/ai/application/tools/`
- `UserGuideTools` : `@Tool("Recherche dans le guide utilisateur ELYKIA filtré selon le rôle de l'utilisateur")`.
- `SchemaInspectionTools` : `@Tool("Liste les tables et colonnes d'un domaine métier autorisé")`.
- `SqlQueryTools` : `@Tool("Exécute une requête SQL SELECT en lecture seule sur les données autorisées")`.
  - **Sécurité** : `AiUserContext` est injecté uniquement via `ToolContext` (jamais exposé comme argument au LLM).
  - En cas d'erreur SQL (validation ou PostgreSQL), l'outil retourne le message d'erreur structuré au LLM qui se corrige automatiquement dans la boucle `ToolCallingAdvisor` (bornée à `maxToolCalls = 5`).
- `BusinessKpiTools` (optionnel, derrière `allowedDependencies` Modulith sur des `@NamedInterface("api")` en lecture seule) : outils déterministes pour les KPIs les plus demandés (ex. synthèse ventes du jour, taux de recouvrement, alertes stock) afin d'éliminer les erreurs SQL sur les questions standards.

#### [MODIFY] [`AiConfiguration.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/infrastructure/config/AiConfiguration.java) & [`AiOrchestratorService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiOrchestratorService.java)
- Activer `ToolCallingAdvisor` (obligatoire en Spring AI 2.x, `ChatModel` ne faisant plus la boucle d'outils).
- Ajouter un `SafeGuardAdvisor` (Spring AI 2.1) + un `Advisor` custom de garde-fou (anti-prompt-injection / blocage de mots-clés sensibles).
- Gérer un feature flag `elykia.ai.agentic-mode=false` initialement pour déployer et comparer sereinement avec le pipeline classique avant bascule.

---

### Lot 4 — RAG Modulaire Spring AI 2.1 & Embeddings multi-providers (P2)

**Objectif** : activer une vraie recherche sémantique filtrée par rôle en production (sans dépendre d'Ollama) et persistée entre redémarrages.

#### [MODIFY] [`backend/pom.xml`](file:///home/antigravity/AQUILA04/ELYKIA/backend/pom.xml) & [`AiEmbeddingConfiguration.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/infrastructure/config/AiEmbeddingConfiguration.java) & [`AiProviderEnvironmentPostProcessor.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/infrastructure/config/AiProviderEnvironmentPostProcessor.java)
- Ajouter `spring-ai-rag` et `spring-ai-starter-model-google-genai-embedding` (+ `spring-ai-starter-vector-store-pgvector` si Option A retenue).
- Permettre de choisir `elykia.ai.help.embedding-provider` (`none` | `ollama` | `gemini` | `openai`), et corriger `AiProviderEnvironmentPostProcessor` pour configurer `spring.ai.model.embedding.text` selon le provider choisi.

#### [MODIFY] [`UserGuideRagService.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/UserGuideRagService.java) & [DELETE/REPLACE] [`GuideVectorSearch.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/GuideVectorSearch.java)
- Remplacer `GuideVectorSearch` (`ConcurrentHashMap` + boucle 1 par 1) par un `VectorStore` alimenté en **batch** via `VectorStore.upsert()` (nouveauté Spring AI 2.1, idempotent via un hash SHA-256 du fichier `user-guide-index.json` : ré-indexation uniquement quand le guide change).
- Utiliser **`RetrievalAugmentationAdvisor`** avec :
  - `CompressionQueryTransformer` (réécriture des questions de suivi à partir de la session).
  - `VectorStoreDocumentRetriever` avec `similarityThreshold` et `FilterExpression` dynamique sur `roles` (ex. `roles in ['commercial', 'all']`), combiné à un repli/fusion hybride si aucun résultat vectoriel.
  - `ContextualQueryAugmenter.builder().allowEmptyContext(true)`.
- Mapper les profils ELYKIA (`PROMOTER` → `commercial`, `GESTIONNAIRE` → `manager`, `STOREKEEPER` → `storekeeper`, `RECOVERY_MANAGER` → `recovery_manager`, `ADMIN`/`SUPER_ADMIN` → tous).

#### [MODIFY] [`deploy/docker-compose.prod.yml`](file:///home/antigravity/AQUILA04/ELYKIA/deploy/docker-compose.prod.yml) & [`deploy/docker-compose.test.yml`](file:///home/antigravity/AQUILA04/ELYKIA/deploy/docker-compose.test.yml) *(si Option A retenue)*
- Remplacer `image: postgres:15` par `image: pgvector/pgvector:pg15`.

---

### Lot 5 — Gouvernance, Rétention, Évaluation & Documentation (P3)

- **Rate limiting** ([`AiRateLimiter.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/application/AiRateLimiter.java) & [`AiExceptionAdvice.java`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/ai/web/AiExceptionAdvice.java)) : injecter `Clock`, basculer sur un cache borné Caffeine (ou compteur Postgres `ai_query_log` pour résister aux redémarrages), et renvoyer HTTP `429 Too Many Requests` avec une exception dédiée `AiRateLimitExceededException`.
- **Purge des conversations** : ajouter un `@Scheduled` (protégé par ShedLock, déjà présent dans `pom.xml`) supprimant les `ai_conversation` (et sessions Spring AI associées) plus anciennes que `elykia.ai.conversation.retention-days`.
- **Suite d'évaluation IA** : créer un jeu de test `backend/src/test/resources/ai/eval-dataset.json` (30–50 questions DATA & HOW_TO) vérifiant la classification, la génération SQL valide (contre le schéma), l'isolation RLS (agence A vs B, promoteur A vs B, tables `staff_*`), et la non-fuite de documentation admin.
- **Documentation & Changelog** : mettre à jour `docs/CHANGELOG.md` (incréments SemVer backend + frontend), `memory-bank/activeContext.md` / `techContext.md` / `decisions.md`, `user-guide/docs/` (si l'UI chat évolue) + régénérer `user-guide-index.json`, et mettre à jour `backend/docs/AI_ASSISTANT.md`.

---

## 5. Plan de vérification

### Tests automatisés (après chaque lot)
- **Backend (tests unitaires + sécurité + Modulith)** :
  ```bash
  cd backend && mvn test -Dtest="com.optimize.elykia.ai.**"
  cd backend && mvn test -Dtest="ModularityTests"
  ```
- **Backend (build complet + seuils JaCoCo + migrations Flyway)** :
  ```bash
  cd backend && mvn test
  ```
- **Garde-fou Flyway** (dès ajout de `V122+`) :
  ```bash
  python3 .github/scripts/check-flyway-versions.py
  ```
- **Frontend (tests Vitest + architecture + tokens `--ely-*` + build)** :
  ```bash
  cd frontend && npm run test:ci -- --include='src/app/features/ai-chat/**/*.spec.ts'
  cd frontend && npm run build
  python3 .github/scripts/check-frontend-architecture.py
  python3 .github/scripts/check-frontend-design-tokens.py
  ```

### Vérification manuelle
1. **Démarrage avec `provider=stub` et `provider=gemini`** : vérifier `GET /api/v1/ai/health` (modèle réel, `exposeSql`, nombre de tables) et l'absence de `WARN` Anthropic/Spring AI dépréciés dans les logs.
2. **Isolation multi-agences & rôles** :
   - Connecté en `PROMOTER` agence A : demander le CA global → vérifier que seuls ses propres dossiers de l'agence A sont retournés ; demander la liste des salaires/contrats `staff_contract` → refusé.
   - Connecté en `PROMOTER` : poser une question sur un écran admin → vérifier qu'aucune source `roles: [admin]` n'est retournée.
3. **Mémoire conversationnelle (Lot 2)** : demander « Quel est le CA du jour ? » puis « Et hier ? » → vérifier que l'assistant comprend le contexte.
4. **Streaming SSE (Lot 2)** : vérifier l'affichage progressif des tokens, des étapes de statut, du tableau de données et du bouton « Arrêter ».
5. **Observabilité (Lot 1)** : vérifier les colonnes `prompt_tokens`, `completion_tokens`, `model`, `provider` dans `ai_query_log` et les métriques sur `/actuator/prometheus`.
