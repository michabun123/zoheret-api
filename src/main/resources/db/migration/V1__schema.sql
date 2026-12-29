CREATE TABLE city (
    code       varchar(60) PRIMARY KEY,
    name_he    varchar(60) NOT NULL,
    name_ru    varchar(60) NOT NULL,
    name_en    varchar(60) NOT NULL,
    added_by   uuid,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_city_name_he ON city (lower(name_he));

CREATE TABLE app_user (
    id            uuid PRIMARY KEY,
    role          varchar(10)  NOT NULL CHECK (role IN ('CLEANER', 'CLIENT')),
    name          varchar(80)  NOT NULL,
    phone         varchar(16)  NOT NULL UNIQUE,
    whatsapp      varchar(16)  NOT NULL,
    password_hash varchar(100) NOT NULL,
    ui_language   varchar(2)   NOT NULL CHECK (ui_language IN ('HE', 'RU', 'EN')),
    created_at    timestamptz  NOT NULL
);

CREATE TABLE cleaner_profile (
    user_id        uuid PRIMARY KEY REFERENCES app_user (id) ON DELETE CASCADE,
    about          varchar(600) NOT NULL DEFAULT '',
    contact_method varchar(10)  NOT NULL CHECK (contact_method IN ('PHONE', 'WHATSAPP', 'SMS')),
    contact_from   time         NOT NULL,
    contact_to     time         NOT NULL,
    visible        boolean      NOT NULL
);
CREATE TABLE cleaner_language (
    user_id  uuid        NOT NULL REFERENCES cleaner_profile (user_id) ON DELETE CASCADE,
    language varchar(12) NOT NULL,
    PRIMARY KEY (user_id, language)
);
CREATE TABLE cleaner_city (
    user_id         uuid        NOT NULL REFERENCES cleaner_profile (user_id) ON DELETE CASCADE,
    city_code       varchar(60) NOT NULL REFERENCES city (code),
    price_per_hour  integer     NOT NULL CHECK (price_per_hour > 0),
    transport_price integer     NOT NULL CHECK (transport_price >= 0),
    PRIMARY KEY (user_id, city_code)
);
CREATE INDEX ix_cleaner_city_code ON cleaner_city (city_code);
CREATE TABLE cleaner_work_day (
    user_id     uuid       NOT NULL REFERENCES cleaner_profile (user_id) ON DELETE CASCADE,
    day_of_week varchar(9) NOT NULL,
    start_time  time       NOT NULL,
    end_time    time       NOT NULL,
    PRIMARY KEY (user_id, day_of_week),
    CHECK (end_time > start_time)
);
CREATE TABLE cleaner_day_off (
    user_id uuid NOT NULL REFERENCES cleaner_profile (user_id) ON DELETE CASCADE,
    day     date NOT NULL,
    PRIMARY KEY (user_id, day)
);

CREATE TABLE client_profile (
    user_id          uuid PRIMARY KEY REFERENCES app_user (id) ON DELETE CASCADE,
    city_code        varchar(60) REFERENCES city (code),
    address          varchar(200) NOT NULL DEFAULT '',
    latitude         double precision,
    longitude        double precision,
    preferred_day    varchar(9),
    preferred_time   time,
    duration_minutes integer,
    frequency        varchar(10)
);

CREATE TABLE booking (
    id               uuid PRIMARY KEY,
    client_id        uuid         NOT NULL REFERENCES app_user (id),
    cleaner_id       uuid         NOT NULL REFERENCES app_user (id),
    city_code        varchar(60)  NOT NULL REFERENCES city (code),
    address          varchar(200) NOT NULL,
    latitude         double precision,
    longitude        double precision,
    start_date       date         NOT NULL,
    start_time       time         NOT NULL,
    duration_minutes integer      NOT NULL CHECK (duration_minutes BETWEEN 60 AND 720),
    frequency        varchar(10)  NOT NULL CHECK (frequency IN ('ONE_TIME', 'WEEKLY', 'BIWEEKLY', 'MONTHLY')),
    note             varchar(500) NOT NULL DEFAULT '',
    price_per_hour   integer      NOT NULL,
    transport_price  integer      NOT NULL,
    status           varchar(10)  NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED', 'EXPIRED')),
    created_at       timestamptz  NOT NULL,
    updated_at       timestamptz  NOT NULL,
    version          bigint       NOT NULL
);
CREATE INDEX ix_booking_client ON booking (client_id, created_at DESC);
CREATE INDEX ix_booking_cleaner ON booking (cleaner_id, status);
-- The same request cannot be waiting twice, even after a double click
CREATE UNIQUE INDEX ux_booking_pending ON booking (client_id, cleaner_id, start_date, start_time) WHERE status = 'PENDING';

CREATE TABLE notification (
    id         uuid PRIMARY KEY,
    user_id    uuid        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    type       varchar(20) NOT NULL,
    booking_id uuid        NOT NULL REFERENCES booking (id) ON DELETE CASCADE,
    is_read    boolean     NOT NULL,
    created_at timestamptz NOT NULL
);
CREATE INDEX ix_notification_user ON notification (user_id, created_at DESC);

CREATE TABLE push_subscription (
    id         uuid PRIMARY KEY,
    user_id    uuid          NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    endpoint   varchar(1000) NOT NULL UNIQUE,
    p256dh     varchar(200)  NOT NULL,
    auth       varchar(100)  NOT NULL,
    created_at timestamptz   NOT NULL
);
CREATE INDEX ix_push_user ON push_subscription (user_id);
