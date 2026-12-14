UPDATE manufacturing_component_workflows w
SET final_price = CASE
    WHEN w.negotiation_price IS NULL THEN NULL
    ELSE ROUND(w.negotiation_price * p.quantity, 2)
END
FROM design_register_parts p
WHERE p.id = w.design_part_id;

UPDATE electrical_procurement_workflows w
SET final_price = CASE
    WHEN w.negotiation_price IS NULL THEN NULL
    ELSE ROUND(w.negotiation_price * p.quantity, 2)
END
FROM electrical_parts p
WHERE p.id = w.electrical_part_id
    AND w.workflow_type = 'MANUFACTURE';
