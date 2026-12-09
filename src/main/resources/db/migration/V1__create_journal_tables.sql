
CREATE TABLE journal_entries (
    id BIGINT NOT NULL AUTO_INCREMENT,
    entry_date DATE NOT NULL,
    description VARCHAR(500) NOT NULL,
    posted_at DATETIME(6) NOT NULL,
    reverses_entry_id BIGINT NULL,
    tenant_id VARCHAR(64) NOT NULL,
    idempotency_key VARCHAR(100) NULL,

    CONSTRAINT pk_journal_entries
        PRIMARY KEY (id),

    CONSTRAINT uq_entry_tenant_idempotency_key
        UNIQUE (tenant_id, idempotency_key),

    CONSTRAINT fk_reversal_entry
        FOREIGN KEY (reverses_entry_id)
        REFERENCES journal_entries (id),

    CONSTRAINT uq_reversal_once
        UNIQUE (reverses_entry_id)

) ENGINE=InnoDB;


CREATE TABLE journal_lines (
    id BIGINT NOT NULL AUTO_INCREMENT,
    entry_id BIGINT NOT NULL,
    account_code VARCHAR(50) NOT NULL,
    direction VARCHAR(6) NOT NULL,
    amount DECIMAL(19,4) NOT NULL,
    tenant_id VARCHAR(64) NOT NULL,

    CONSTRAINT pk_journal_lines
        PRIMARY KEY (id),

    CONSTRAINT fk_line_entry
        FOREIGN KEY (entry_id)
        REFERENCES journal_entries (id),

    CONSTRAINT check_amount_positive
        CHECK (amount > 0),

    CONSTRAINT chk_direction
        CHECK (direction IN ('DEBIT', 'CREDIT'))

) ENGINE=InnoDB;


CREATE INDEX idx_entry_tenant_date
    ON journal_entries (tenant_id, entry_date, id);

CREATE INDEX idx_line_tenant_account
    ON journal_lines (tenant_id, account_code);
    
 
CREATE TABLE payment_events (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
 event_id          VARCHAR(64)   NOT NULL,
    tenant_id         VARCHAR(64)   NOT NULL,
    amount            DECIMAL(19,4) NOT NULL,   
    currency          CHAR(3)       NOT NULL,
    settled_at        DATETIME(6)   NOT NULL,
 	status            VARCHAR(10)   NOT NULL,
	entry_id          BIGINT        NULL,
	received_at       DATETIME(6)   NOT NULL,
	CONSTRAINT pk_payment_events PRIMARY KEY (id),
	CONSTRAINT uq_payment_event_id UNIQUE (event_id),
	CONSTRAINT fk_payment_event_entry FOREIGN KEY (entry_id) REFERENCES journal_entries (id),
	 CONSTRAINT chk_payment_event_status CHECK (status IN ('RECEIVED', 'PROCESSED'))
) ENGINE = InnoDB;

CREATE INDEX idx_payment_event_status ON payment_events (status, received_at);
    
