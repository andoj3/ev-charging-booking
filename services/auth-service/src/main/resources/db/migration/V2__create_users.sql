CREATE TABLE users (
    id            uuid         PRIMARY KEY DEFAULT gen_random_uuid(),
    email         varchar(254) NOT NULL,
    password_hash varchar(255) NOT NULL,
    display_name  varchar(50)  NOT NULL,
    role          varchar(20)  NOT NULL,
    enabled       boolean      NOT NULL DEFAULT true,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT users_email_uk UNIQUE (email),
    CONSTRAINT users_role_ck CHECK (role IN ('DRIVER', 'STATION_ADMIN', 'SUPER_ADMIN')),
    CONSTRAINT users_display_name_ck CHECK (btrim(display_name) <> '')
);

CREATE UNIQUE INDEX users_single_super_admin_uk ON users (role) WHERE role = 'SUPER_ADMIN';
