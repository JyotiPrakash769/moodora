-- Phase 5: hidden gems and time-aware picks.
-- Providers score popularity on different scales (TVmaze ~75–85, Wikidata 2–86), so "lesser-known" is judged
-- against titles from the same source. A source too small to compare within (such as a hand-curated seed)
-- gets no percentile: its titles are never called hidden gems. A view keeps it current as ingestion updates
-- popularity; at this catalogue size the window costs a few milliseconds per query.
CREATE VIEW title_popularity AS
SELECT id, CASE WHEN n >= 200 THEN pct END AS pct
FROM (SELECT id,
             count(*) OVER (PARTITION BY source_id) AS n,
             percent_rank() OVER (PARTITION BY source_id ORDER BY popularity) AS pct
      FROM titles) ranked;
