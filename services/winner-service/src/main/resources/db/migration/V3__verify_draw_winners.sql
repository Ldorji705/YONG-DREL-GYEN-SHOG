-- Winners recorded by a published draw (non-null prize_tier) are verified by the draw itself.
-- Earlier draw results were stored without verified_at, which blocked prize claims.
UPDATE winners SET verified_at = UTC_TIMESTAMP(6) WHERE prize_tier IS NOT NULL AND verified_at IS NULL;
