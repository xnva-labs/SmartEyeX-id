# Backend SmartEyeX

Python 3.12 · Flask · SQLite (WAL) · `cryptography` · PyJWT. Rancangan: [docs/ARCHITECTURE.md](../docs/ARCHITECTURE.md). API: [docs/openapi.yaml](../docs/openapi.yaml). Konfigurasi: [docs/CONFIGURATION.md](../docs/CONFIGURATION.md). Operasi: [docs/OPERATIONS.md](../docs/OPERATIONS.md).

```bash
pip install -r requirements-dev.txt
python -m unittest discover -s tests -t .       # seluruh tes
python -m tools.gen_openapi                     # regenerasi ../docs/openapi.yaml
python -m xnva --help                           # CLI operator
gunicorn xnva.wsgi:app                          # produksi (lihat Dockerfile)
```

```
xnva/
  app.py config.py db.py schema.py        aplikasi, konfigurasi, SQLite, skema (dua database)
  crypto.py audit.py kb.py orgs.py        kripto + keyring, audit berantai, knowledge base, provisioning
  security.py validate.py errors.py       JWT/RBAC/rate limit, validasi, error JSON
  api/                                    auth, personal, devices, xnai_api, ent_admin, ent_work, ent_insight, misc
  xnai/                                   provider (OpenAI-compatible/Anthropic), prompt, sanitasi gambar, layanan
  maintenance.py cli.py                   retensi, CLI
tests/                                    113 kasus tes terdefinisi (termasuk server penyedia tiruan lokal untuk XNAI; hasil penuh perlu diverifikasi di CI)
```

## Educational Mode API (v1)

The personal-account authenticated Educational Mode endpoints are available under `/v1/education`:

- `POST /classes` and `GET /classes`: teacher-owned classes.
- `POST /classes/{class_id}/students` and `DELETE /classes/{class_id}/students/{student_id}`: roster membership by existing account email.
- `POST /classes/{class_id}/sessions`: start a class session with a validated policy.
- `PUT /sessions/{session_id}/policy`: update an active session's policy.
- `POST /sessions/{session_id}/end`: end a session (idempotent).
- `GET /student/active`: list sessions for a student's enrolled classes.

The API contract is included in `docs/openapi.yaml` and is generated from `tools/gen_openapi.py`.
The Android teacher/student control-center UI, student progress submission, quiz execution, and
client-side classroom restrictions are not yet connected to these endpoints; these are not to be
represented as working Education Mode capabilities until implemented and verified.

Session policy defaults to lockdown enabled, private tutor and quiz enabled, translation disabled. Translation is rejected unless lockdown is enabled. A configured session duration is enforced lazily on every relevant API read/write path; expiration is persisted and audited, and an expired session no longer blocks a new class session. Educational tables are introduced in a forward-only personal-database migration. Teacher class ownership is checked on every management route; student views expose only sessions in enrolled classes. This backend capability is not evidence of Android/iOS device enforcement: physical-device validation remains a separate release gate.
