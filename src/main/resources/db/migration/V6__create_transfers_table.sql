-- V6: Create transfers table to record player team changes (Issue #62).
-- TransferService updates players (team_id, jersey_number) and inserts into transfers in one transaction.
-- ON DELETE RESTRICT: players and teams referenced by transfer history cannot be deleted by mistake.

SET lock_timeout = '15s';

CREATE TABLE transfers (
    id                 bigint                   GENERATED ALWAYS AS IDENTITY,
    player_id          bigint                   NOT NULL,
    from_team_id       bigint                   NOT NULL,
    to_team_id         bigint                   NOT NULL,
    new_jersey_number  smallint                 NOT NULL,
    transferred_at     timestamp with time zone NOT NULL,

    CONSTRAINT pk_transfers PRIMARY KEY (id),
    CONSTRAINT fk_transfers_player FOREIGN KEY (player_id) REFERENCES players (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfers_from_team FOREIGN KEY (from_team_id) REFERENCES teams (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfers_to_team FOREIGN KEY (to_team_id) REFERENCES teams (id) ON DELETE RESTRICT,
    CONSTRAINT ck_transfers_different_teams CHECK (from_team_id <> to_team_id),
    CONSTRAINT ck_transfers_jersey_number CHECK (new_jersey_number BETWEEN 0 AND 99)
);

CREATE INDEX idx_transfers_player_id ON transfers (player_id);
CREATE INDEX idx_transfers_transferred_at ON transfers (transferred_at DESC, id DESC);
