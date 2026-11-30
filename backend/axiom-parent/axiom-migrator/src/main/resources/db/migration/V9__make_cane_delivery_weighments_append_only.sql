-- Persisted cane delivery weighments are immutable source records.
-- Runtime corrections or reversals require a separately approved, auditable workflow.
REVOKE UPDATE, DELETE ON TABLE axiom.cane_delivery_weighment FROM axiom_app;
