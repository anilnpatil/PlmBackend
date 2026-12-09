DO $$
BEGIN
    IF to_regclass('functional_areas') IS NOT NULL
        AND EXISTS (SELECT 1 FROM functional_areas WHERE code = 'ELECTRICAL')
        AND NOT EXISTS (SELECT 1 FROM functional_areas WHERE code = 'ELECTRICAL_DESIGN') THEN
        UPDATE functional_areas
        SET code = 'ELECTRICAL_DESIGN',
            name = 'Electrical Design'
        WHERE code = 'ELECTRICAL';
    END IF;
END $$;
