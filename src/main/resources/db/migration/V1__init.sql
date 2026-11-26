CREATE EXTENSION IF NOT EXISTS vector;

CREATE SEQUENCE IF NOT EXISTS posts_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS post_comments_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS tags_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS users_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS user_votes_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS tags (
    id BIGINT NOT NULL PRIMARY KEY,
    name VARCHAR(40) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS users (
    id BIGINT NOT NULL PRIMARY KEY,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL
);

CREATE TABLE IF NOT EXISTS posts (
    id BIGINT NOT NULL PRIMARY KEY,
    title VARCHAR(100) NOT NULL,
    content TEXT NOT NULL,
    embedding vector(1024)
);

CREATE TABLE IF NOT EXISTS post_tags (
    post_id BIGINT NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
    tag_id BIGINT NOT NULL REFERENCES tags(id) ON DELETE CASCADE,
    PRIMARY KEY (post_id, tag_id)
);

CREATE TABLE IF NOT EXISTS post_comments (
    id BIGINT NOT NULL PRIMARY KEY,
    post_id BIGINT NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
    review VARCHAR(250) NOT NULL,
    embedding vector(1024)
);

CREATE TABLE IF NOT EXISTS user_votes (
    id BIGINT NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    comment_id BIGINT NOT NULL REFERENCES post_comments(id) ON DELETE CASCADE,
    score INTEGER NOT NULL,
    CONSTRAINT uq_user_vote UNIQUE (user_id, comment_id)
);

-- HNSW indexes using vector_cosine_ops to match the <=> cosine distance operator
CREATE INDEX IF NOT EXISTS idx_posts_embedding
    ON posts USING hnsw (embedding vector_cosine_ops);

CREATE INDEX IF NOT EXISTS idx_post_comments_embedding
    ON post_comments USING hnsw (embedding vector_cosine_ops);
