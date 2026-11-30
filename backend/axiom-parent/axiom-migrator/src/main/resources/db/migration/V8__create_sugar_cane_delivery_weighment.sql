-- First persisted sugar-industry capability: tenant-owned weighbridges and raw cane weighments.
-- This migration deliberately does not encode acceptance, quality, recovery, price or settlement rules.

INSERT INTO axiom.permission (code, description) VALUES
    ('weighbridge:read', 'View tenant weighbridges'),
    ('weighbridge:manage', 'Create and manage tenant weighbridges'),
    ('cane-delivery:read', 'View cane delivery weighments'),
    ('cane-delivery:manage', 'Register cane delivery weighments')
ON CONFLICT (code) DO NOTHING;

CREATE TABLE axiom.weighbridge (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES axiom.tenant (id),
    organization_id UUID NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(160) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_weighbridge_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_weighbridge_tenant_org_id UNIQUE (tenant_id, organization_id, id),
    CONSTRAINT uq_weighbridge_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT fk_weighbridge_organization_same_tenant
        FOREIGN KEY (tenant_id, organization_id)
        REFERENCES axiom.organization (tenant_id, id),
    CONSTRAINT ck_weighbridge_code_nonblank CHECK (length(btrim(code)) > 0),
    CONSTRAINT ck_weighbridge_name_nonblank CHECK (length(btrim(name)) > 0),
    CONSTRAINT ck_weighbridge_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX ix_weighbridge_tenant_organization
    ON axiom.weighbridge (tenant_id, organization_id, status);

ALTER TABLE axiom.weighbridge ENABLE ROW LEVEL SECURITY;
ALTER TABLE axiom.weighbridge FORCE ROW LEVEL SECURITY;
CREATE POLICY weighbridge_tenant_isolation ON axiom.weighbridge
    AS PERMISSIVE
    FOR ALL
    TO axiom_app
    USING (tenant_id = NULLIF(current_setting('axiom.tenant_id', true), '')::UUID)
    WITH CHECK (tenant_id = NULLIF(current_setting('axiom.tenant_id', true), '')::UUID);

CREATE TABLE axiom.cane_delivery_weighment (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES axiom.tenant (id),
    mill_organization_id UUID NOT NULL,
    supplier_party_id UUID NOT NULL,
    weighbridge_id UUID NOT NULL,
    vehicle_registration VARCHAR(32) NOT NULL,
    gross_kilograms NUMERIC NOT NULL,
    tare_kilograms NUMERIC NOT NULL,
    weighed_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_cane_delivery_weighment_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_cane_delivery_weighment_supplier_same_tenant
        FOREIGN KEY (tenant_id, supplier_party_id)
        REFERENCES axiom.party (tenant_id, id),
    CONSTRAINT fk_cane_delivery_weighment_mill_weighbridge_same_tenant
        FOREIGN KEY (tenant_id, mill_organization_id, weighbridge_id)
        REFERENCES axiom.weighbridge (tenant_id, organization_id, id),
    CONSTRAINT ck_cane_delivery_vehicle_nonblank
        CHECK (length(btrim(vehicle_registration)) > 0),
    CONSTRAINT ck_cane_delivery_gross_nonnegative CHECK (gross_kilograms >= 0),
    CONSTRAINT ck_cane_delivery_tare_nonnegative CHECK (tare_kilograms >= 0),
    CONSTRAINT ck_cane_delivery_tare_not_above_gross CHECK (tare_kilograms <= gross_kilograms)
);

CREATE INDEX ix_cane_delivery_tenant_mill_time
    ON axiom.cane_delivery_weighment (tenant_id, mill_organization_id, weighed_at DESC, id);

CREATE INDEX ix_cane_delivery_tenant_supplier_time
    ON axiom.cane_delivery_weighment (tenant_id, supplier_party_id, weighed_at DESC);

ALTER TABLE axiom.cane_delivery_weighment ENABLE ROW LEVEL SECURITY;
ALTER TABLE axiom.cane_delivery_weighment FORCE ROW LEVEL SECURITY;
CREATE POLICY cane_delivery_weighment_tenant_isolation ON axiom.cane_delivery_weighment
    AS PERMISSIVE
    FOR ALL
    TO axiom_app
    USING (tenant_id = NULLIF(current_setting('axiom.tenant_id', true), '')::UUID)
    WITH CHECK (tenant_id = NULLIF(current_setting('axiom.tenant_id', true), '')::UUID);


-- The runtime role receives only the DML required by these new application tables.
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    axiom.weighbridge,
    axiom.cane_delivery_weighment
TO axiom_app;
