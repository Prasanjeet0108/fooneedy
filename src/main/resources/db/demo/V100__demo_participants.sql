-- Demo data (only loaded with the "demo" profile). Fictional organisations in Bengaluru.

INSERT INTO donor (name, donor_type, email, phone, latitude, longitude) VALUES
    ('Spice Route Kitchen',      'RESTAURANT', 'spiceroute@example.com',  '+91-80-1000-0001', 12.9784, 77.6408),
    ('Hotel Lakeview Grand',     'HOTEL',      'lakeview@example.com',    '+91-80-1000-0002', 12.9822, 77.6200),
    ('Royal Feast Caterers',     'CATERER',    'royalfeast@example.com',  '+91-80-1000-0003', 12.9299, 77.5826),
    ('Fresh Basket Grocery',     'GROCERY',    'freshbasket@example.com', '+91-80-1000-0004', 12.9352, 77.6245),
    ('Annapoorna Tiffin Centre', 'RESTAURANT', 'annapoorna@example.com',  '+91-80-1000-0005', 13.0031, 77.5643),
    ('Tech Park Cafeteria',      'CATERER',    'techpark@example.com',    '+91-80-1000-0006', 12.9698, 77.7500),
    ('Highway Dhaba Hoskote',    'RESTAURANT', 'hoskote@example.com',     '+91-80-1000-0007', 13.0707, 77.7982);

INSERT INTO recipient (name, org_type, email, phone, latitude, longitude, daily_capacity,
                       accepts_veg, accepts_non_veg, has_refrigeration) VALUES
    ('Hope Night Shelter',            'SHELTER',           'hope@example.org',        '+91-80-2000-0001', 12.9857, 77.6057, 120, TRUE,  TRUE,  TRUE),
    ('Little Stars Children''s Home', 'ORPHANAGE',         'littlestars@example.org', '+91-80-2000-0002', 12.9255, 77.5468,  80, TRUE,  FALSE, FALSE),
    ('Sunset Elders Home',            'OLD_AGE_HOME',      'sunset@example.org',      '+91-80-2000-0003', 12.9406, 77.5738,  60, TRUE,  FALSE, TRUE),
    ('Seva Community Kitchen',        'COMMUNITY_KITCHEN', 'seva@example.org',        '+91-80-2000-0004', 13.0076, 77.6955, 200, TRUE,  TRUE,  TRUE),
    ('Footpath Friends Foundation',   'NGO',               'footpath@example.org',    '+91-80-2000-0005', 12.9767, 77.5713, 150, TRUE,  TRUE,  FALSE),
    ('Silver Oak Shelter for Women',  'SHELTER',           'silveroak@example.org',   '+91-80-2000-0006', 12.9116, 77.6474,  70, TRUE,  TRUE,  FALSE),
    ('Green Hands NGO',               'NGO',               'greenhands@example.org',  '+91-80-2000-0007', 13.0358, 77.5970, 100, TRUE,  FALSE, FALSE);
