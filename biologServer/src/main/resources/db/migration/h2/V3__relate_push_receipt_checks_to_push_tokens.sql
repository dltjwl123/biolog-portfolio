DELETE FROM push_receipt_checks receipt
WHERE NOT EXISTS (
    SELECT 1
    FROM push_tokens token
    WHERE token.id = receipt.push_token_id
);

ALTER TABLE push_receipt_checks
    ADD CONSTRAINT fk_push_receipt_check_push_token
    FOREIGN KEY (push_token_id) REFERENCES push_tokens (id) ON DELETE CASCADE;
