-- Sign-in tokens issued before this moment are refused. A password reset moves it forward, which signs out all devices.
ALTER TABLE app_user ADD COLUMN tokens_valid_from timestamptz;
UPDATE app_user SET tokens_valid_from = date_trunc('second', created_at);
ALTER TABLE app_user ALTER COLUMN tokens_valid_from SET NOT NULL;
