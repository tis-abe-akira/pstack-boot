CREATE SEQUENCE IF NOT EXISTS todo_id_seq START WITH 1;

-- status has no CHECK (status IN ('OPEN', 'DONE')): in H2 2.4.240 a CHECK that compares strings fails with
-- "The database has been closed" once the connection that ran this script is closed. TodoStatus constrains it.
CREATE TABLE IF NOT EXISTS todo (
    id         BIGINT PRIMARY KEY,
    title      VARCHAR(400) NOT NULL,
    status     VARCHAR(4) NOT NULL,
    version    BIGINT NOT NULL CHECK (version >= 0),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
