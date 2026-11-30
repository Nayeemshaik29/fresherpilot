-- Jobs saved before the tracker existed get a "Saved" card too (idempotent).
INSERT INTO applications (user_id, job_id, company, role, apply_url, stage, source)
SELECT m.user_id, j.id, j.company, j.title, j.apply_url, 'SAVED', 'JOB'
FROM job_matches m JOIN jobs j ON j.id = m.job_id
WHERE m.status = 'SAVED'
ON CONFLICT DO NOTHING;
