INSERT INTO auralife.approval_policies(
    record_type, action, required_level_count, all_required, due_hours,
    allow_self_approval, downstream_action, active
) VALUES (
    'OTHER', 'HEALER_AVAILABILITY_CHANGE', 1, true, 48, false,
    'APPLY_HEALER_AVAILABILITY_CHANGE', true
) ON CONFLICT (record_type, action) DO UPDATE SET
    required_level_count=EXCLUDED.required_level_count,
    all_required=EXCLUDED.all_required,
    due_hours=EXCLUDED.due_hours,
    allow_self_approval=EXCLUDED.allow_self_approval,
    downstream_action=EXCLUDED.downstream_action,
    active=true,
    updated_at=now();

DELETE FROM auralife.approval_policy_levels
WHERE policy_id = (
    SELECT id FROM auralife.approval_policies
    WHERE record_type='OTHER' AND action='HEALER_AVAILABILITY_CHANGE'
);

INSERT INTO auralife.approval_policy_levels(
    policy_id, level_number, required_role, required_count, minimum_approvals, sequential
)
SELECT id, 1, 'ADMIN', 1, 1, true
FROM auralife.approval_policies
WHERE record_type='OTHER' AND action='HEALER_AVAILABILITY_CHANGE';
