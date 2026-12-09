-- PaisaProof schema. Money is stored as whole paise (BIGINT), never as floating point.

CREATE TABLE app_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(16)  NOT NULL,
    created_at    TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_app_user_username UNIQUE (username)
);

CREATE TABLE account (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_user_id BIGINT       NULL,
    upi_handle    VARCHAR(80)  NOT NULL,
    display_name  VARCHAR(80)  NOT NULL,
    type          VARCHAR(16)  NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    balance_paise BIGINT       NOT NULL,
    created_at    TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_account_upi_handle UNIQUE (upi_handle),
    CONSTRAINT fk_account_owner FOREIGN KEY (owner_user_id) REFERENCES app_user (id)
);

CREATE TABLE transfer (
    id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    requested_by     BIGINT       NOT NULL,
    idempotency_key  VARCHAR(64)  NOT NULL,
    request_hash     CHAR(64)     NOT NULL,
    from_account_id  BIGINT       NOT NULL,
    to_account_id    BIGINT       NOT NULL,
    amount_paise     BIGINT       NOT NULL,
    note             VARCHAR(140) NULL,
    status           VARCHAR(16)  NOT NULL,
    reject_reason    VARCHAR(40)  NULL,
    created_at       TIMESTAMP(6) NOT NULL,
    -- The idempotency guarantee lives in the database, not only in application code.
    CONSTRAINT uk_transfer_idempotency UNIQUE (requested_by, idempotency_key),
    CONSTRAINT fk_transfer_from FOREIGN KEY (from_account_id) REFERENCES account (id),
    CONSTRAINT fk_transfer_to FOREIGN KEY (to_account_id) REFERENCES account (id),
    CONSTRAINT ck_transfer_amount CHECK (amount_paise > 0)
);

CREATE TABLE ledger_entry (
    id                  BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    transfer_id         BIGINT       NOT NULL,
    account_id          BIGINT       NOT NULL,
    direction           VARCHAR(8)   NOT NULL,
    amount_paise        BIGINT       NOT NULL,
    balance_after_paise BIGINT       NOT NULL,
    created_at          TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_entry_transfer FOREIGN KEY (transfer_id) REFERENCES transfer (id),
    CONSTRAINT fk_entry_account FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT ck_entry_amount CHECK (amount_paise > 0)
);

CREATE INDEX ix_entry_account ON ledger_entry (account_id, id);

-- The treasury is the bank's own account: deposits are transfers out of it, so it may go negative.
INSERT INTO account (owner_user_id, upi_handle, display_name, type, status, balance_paise, created_at)
VALUES (NULL, 'treasury@paisaproof', 'PaisaProof Treasury', 'SYSTEM', 'ACTIVE', 0, CURRENT_TIMESTAMP(6));
