-- V14: staff 'break' / lunch / closed-day placeholders that were imported from the POS service sheets are not customers or revenue.
UPDATE pos_service_line SET is_blocked = TRUE
 WHERE NOT is_blocked AND customer_name ~* '(break|lunch|closed|holiday)';
