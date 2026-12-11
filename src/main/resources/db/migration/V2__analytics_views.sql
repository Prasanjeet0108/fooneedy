-- =====================================================================
-- Reporting views used by the analytics API.
-- =====================================================================

-- One row per listing with what happened to its meals.
CREATE VIEW v_listing_outcome AS
SELECT l.id                AS listing_id,
       l.donor_id,
       l.diet_type,
       l.status,
       l.quantity_meals,
       l.remaining_meals,
       l.created_at,
       l.expires_at,
       COALESCE(SUM(CASE WHEN a.status <> 'CANCELLED' THEN a.meals END), 0) AS meals_allocated,
       COALESCE(SUM(CASE WHEN a.status =  'DELIVERED' THEN a.meals END), 0) AS meals_delivered,
       CASE WHEN l.status = 'EXPIRED' THEN l.remaining_meals ELSE 0 END      AS meals_wasted,
       MIN(a.created_at)                                                      AS first_allocated_at
FROM food_listing l
LEFT JOIN allocation a ON a.listing_id = l.id
GROUP BY l.id, l.donor_id, l.diet_type, l.status, l.quantity_meals,
         l.remaining_meals, l.created_at, l.expires_at;

-- Meals each recipient has been sent per calendar day (cancelled ones excluded).
CREATE VIEW v_recipient_daily_intake AS
SELECT a.recipient_id,
       CAST(a.created_at AS DATE) AS intake_day,
       SUM(a.meals)               AS meals
FROM allocation a
WHERE a.status <> 'CANCELLED'
GROUP BY a.recipient_id, CAST(a.created_at AS DATE);
