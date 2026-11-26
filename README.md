# PostgreSQL pgvector + JPA / Hibernate + Spring AI Prototype

Full working Spring Boot prototype inspired by Vlad Mihalcea's article:
[How to use PostgreSQL pgvector with JPA, Hibernate, and Spring AI](https://vladmihalcea.com/postgresql-pgvector-jpa-hibernate-spring-ai/).

## Key Features Demonstrated

- **Hibernate / JPA Vector Mapping**: Maps `pgvector`'s `vector(1024)` column directly to `float[]` using Hypersistence Utils `PostgreSQLVectorType` (`@Type(PostgreSQLVectorType.class)`).
- **HNSW Cosine Indexing & Flyway Schema**: `V1__init.sql` enables `CREATE EXTENSION IF NOT EXISTS vector`, creates tables and sequences (`SEQUENCE` for JDBC batching), and adds `hnsw (embedding vector_cosine_ops)` indexes.
- **No DB Connection Held During LLM Calls**: HikariCP `auto-commit: false` + `hibernate.connection.provider_disables_autocommit: true`, and `EmbeddingModel` / `ChatModel` calls happen outside database transactions.
- **Semantic Search & Relational Filtering**: Cosine distance (`<=>`) nearest-neighbor queries combined with SQL `EXISTS` tag filters.
- **Distance Operators Comparison**: Compares `<=>` (cosine), `<->` (Euclidean L2), `<#>` (negative inner product), and `<+>` (taxicab L1).
- **HNSW Index Plan Verification**: `EXPLAIN` endpoint running `SET LOCAL enable_seqscan = off` and `SET LOCAL hnsw.ef_search = 100`.
- **Personalized Recommendations**: Computes each user's interest vector in SQL with `AVG(pc.embedding)` over upvoted comments and excludes already-voted posts.
- **Retrieval-Augmented Generation (RAG)**: Fetches the top 3 matching posts from PostgreSQL and passes them to Ollama `ChatModel`.
- **Interactive Web UI + REST API**: Built-in UI at `http://localhost:8080/`.

---

## Quick Start with Docker

### Option 1: Full All-in-One Stack (PostgreSQL 18 + pgvector + Ollama + App)

```bash
docker compose up --build
```

This starts:
1. `pgvector/pgvector:pg18` on port `5432`
2. `ollama/ollama:latest` on port `11434` and pulls `bge-m3` + `qwen3:8b`
3. `spring-pgvector-rag-demo:latest` on port `8080`

Open **http://localhost:8080** once the app finishes seeding the 10 sample posts and 8 comments.

### Option 2: Use Local Ollama on Host (Faster on macOS / Apple Silicon)

If you already run Ollama locally (`ollama pull bge-m3 && ollama pull qwen3:8b`, or override `OLLAMA_CHAT_MODEL`):

```bash
OLLAMA_CHAT_MODEL=gemma4:e4b docker compose -f compose.host-ollama.yaml up --build
```

### Option 3: Run the Standalone Docker Image Directly

```bash
docker build -t spring-pgvector-rag-demo:latest .

docker run --rm -p 8080:8080 \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://host.docker.internal:5432/pgvector_demo \
  -e SPRING_DATASOURCE_USERNAME=postgres \
  -e SPRING_DATASOURCE_PASSWORD=postgres \
  -e OLLAMA_BASE_URL=http://host.docker.internal:11434 \
  -e OLLAMA_EMBEDDING_MODEL=bge-m3 \
  -e OLLAMA_CHAT_MODEL=qwen3:8b \
  spring-pgvector-rag-demo:latest
```

---

## REST API Examples

```bash
# 1. Semantic search
curl "http://localhost:8080/api/search?query=How+can+I+group+many+writes+together&limit=3"

# 2. Semantic search filtered by relational tag
curl "http://localhost:8080/api/search?query=How+can+I+make+SQL+queries+faster&tag=PostgreSQL&limit=3"

# 3. Compare all 4 pgvector distance operators
curl "http://localhost:8080/api/search/distances?query=How+can+I+prevent+lost+updates&limit=3"

# 4. Verify HNSW index scan via EXPLAIN
curl "http://localhost:8080/api/search/explain?query=How+can+I+prevent+lost+updates&limit=3"

# 5. Personalized recommendations (1 = Alice, 2 = Bob)
curl "http://localhost:8080/api/recommendations/2?limit=3"

# 6. RAG question answering
curl -X POST http://localhost:8080/api/rag/ask \
  -H "Content-Type: application/json" \
  -d '{"question": "How can I speed up saving thousands of entities with Hibernate?"}'
```

---

## Running Tests Locally

Requires Docker (for Testcontainers `pgvector/pgvector:pg18`) and Ollama (`bge-m3` + chat model):

```bash
./mvnw test
# or with installed Maven:
mvn test -DOLLAMA_CHAT_MODEL=gemma4:e4b
```
