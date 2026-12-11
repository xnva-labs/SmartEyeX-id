from tests.helpers import Base


class EducationTests(Base):
    def test_teacher_class_session_policy_and_end(self):
        teacher = self.personal("teacher@school.test")
        student = self.personal("student@school.test")
        created = self.post("/v1/education/classes", {"name": "Fisika 8A", "subject": "Fisika"}, teacher, expect=201).json
        added = self.post(f"/v1/education/classes/{created['id']}/students", {"email": "student@school.test"}, teacher, expect=201).json
        self.assertEqual(added["student_id"], student["user"]["id"])
        self.post(f"/v1/education/classes/{created['id']}/students", {"email": "student@school.test"}, teacher, expect=409)
        actions = [event["action"] for event in self.sv.paudit.query(teacher["user"]["id"], limit=50)]
        self.assertIn("education.student_added", actions)
        session = self.post(f"/v1/education/classes/{created['id']}/sessions",
                            {"title": "Gravitasi", "material": "Benda jatuh karena gravitasi", "policy": {"translation": True}},
                            teacher, expect=201).json
        self.assertTrue(session["policy"]["lockdown"])
        self.assertTrue(session["policy"]["translation"])
        self.assertEqual(session["policy"]["allowed_features"], ["lesson", "tutor", "quiz", "translation"])
        active = self.get("/v1/education/student/active", student, expect=200).json["sessions"]
        self.assertEqual(active[0]["id"], session["id"])
        changed = self.put(f"/v1/education/sessions/{session['id']}/policy",
                           {"translation": False, "private_tutor": False, "quiz": False}, teacher, expect=200).json
        self.assertEqual(changed["policy"]["allowed_features"], ["lesson"])
        ended = self.post(f"/v1/education/sessions/{session['id']}/end", {}, teacher, expect=200).json
        self.assertIsNotNone(ended["ended_at"])
        self.assertEqual(self.get("/v1/education/student/active", student, expect=200).json["sessions"], [])

    def test_student_cannot_manage_teacher_class(self):
        teacher = self.personal("teacher2@school.test")
        student = self.personal("student2@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/sessions", {"title": "Sesi"}, student, expect=404)

    def test_translation_requires_lockdown(self):
        teacher = self.personal("teacher3@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/sessions",
                  {"title": "Sesi", "policy": {"lockdown": False, "translation": True}}, teacher, expect=400)

    def test_session_expires_after_configured_duration_and_unblocks_class(self):
        teacher = self.personal("teacher-expiry@school.test")
        student = self.personal("student-expiry@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas Durasi"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/students", {"email": "student-expiry@school.test"}, teacher, expect=201)
        session = self.post(f"/v1/education/classes/{cl['id']}/sessions",
                            {"title": "Sesi 1", "policy": {"duration_minutes": 1}}, teacher, expect=201).json
        self.sv.pdb.run("UPDATE education_sessions SET started_at=? WHERE id=?",
                        (session["started_at"] - 61_000, session["id"]))

        active = self.get("/v1/education/student/active", student, expect=200).json["sessions"]
        self.assertEqual(active, [])
        expired = self.sv.pdb.one("SELECT ended_at FROM education_sessions WHERE id=?", (session["id"],))
        self.assertEqual(expired["ended_at"], session["started_at"] - 1_000)

        next_session = self.post(f"/v1/education/classes/{cl['id']}/sessions",
                                 {"title": "Sesi 2", "policy": {"duration_minutes": 5}}, teacher, expect=201).json
        self.assertNotEqual(next_session["id"], session["id"])

    def test_policy_ack_records_device_owner_claim_without_claiming_enforcement(self):
        teacher = self.personal("teacher-device-ack@school.test")
        student = self.personal("student-device-ack@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas Device"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/students", {"email": "student-device-ack@school.test"}, teacher, expect=201)
        session = self.post(f"/v1/education/classes/{cl['id']}/sessions",
                            {"title": "Sesi Perangkat", "policy": {"lockdown": True}}, teacher, expect=201).json
        ack = self.post(f"/v1/education/sessions/{session['id']}/policy-ack",
                        {"device_id": "android-test-device", "device_owner": True}, student, expect=200).json
        self.assertTrue(ack["acknowledged"])
        self.assertTrue(ack["device_owner_claim"])
        self.assertTrue(ack["policy_lockdown_required"])
        self.assertNotIn("lockdown_enforced", ack)

    def test_roster_removal_is_audited(self):
        teacher = self.personal("teacher-roster@school.test")
        student = self.personal("student-roster@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas Roster"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/students", {"email": "student-roster@school.test"}, teacher, expect=201)
        self.delete(f"/v1/education/classes/{cl['id']}/students/{student['user']['id']}", teacher, expect=200)
        actions = [event["action"] for event in self.sv.paudit.query(teacher["user"]["id"], limit=50)]
        self.assertIn("education.student_removed", actions)


    def test_quiz_progress_and_private_tutor_policy(self):
        teacher = self.personal("teacher-quiz@school.test")
        student = self.personal("student-quiz@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas Kuis"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/students", {"email": "student-quiz@school.test"}, teacher, expect=201)
        session = self.post(f"/v1/education/classes/{cl['id']}/sessions",
                            {"title": "Aljabar", "material": "Persamaan linear", "policy": {"quiz": True, "private_tutor": True}},
                            teacher, expect=201).json
        quiz = self.post(f"/v1/education/sessions/{session['id']}/quizzes",
                         {"title": "Dasar Aljabar", "questions": [{"prompt": "2x=4, x?", "choices": ["1", "2", "3"], "correct_index": 1}]},
                         teacher, expect=201).json
        self.assertNotIn("answer_key", quiz)
        student_quizzes = self.get(f"/v1/education/sessions/{session['id']}/quizzes", student, expect=200).json["quizzes"]
        self.assertNotIn("correct_index", student_quizzes[0]["questions"][0])
        self.post(f"/v1/education/sessions/{session['id']}/progress", {"material_completed": True}, student, expect=200)
        result = self.post(f"/v1/education/quizzes/{quiz['id']}/submit", {"answers": [1]}, student, expect=200).json
        self.assertEqual(result["score"], 100.0)
        progress = self.get(f"/v1/education/sessions/{session['id']}/progress", teacher, expect=200).json["students"]
        self.assertTrue(progress[0]["material_completed"])
        self.assertEqual(progress[0]["quiz_score"], 100.0)

    def test_quiz_endpoints_enforce_teacher_student_ownership_and_policy(self):
        teacher = self.personal("teacher-policy@school.test")
        student = self.personal("student-policy@school.test")
        outsider = self.personal("outsider-policy@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas Policy"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/students", {"email": "student-policy@school.test"}, teacher, expect=201)
        session = self.post(f"/v1/education/classes/{cl['id']}/sessions",
                            {"title": "Sesi", "policy": {"quiz": False, "private_tutor": False}}, teacher, expect=201).json
        self.post(f"/v1/education/sessions/{session['id']}/quizzes",
                  {"title": "Kuis", "questions": [{"prompt": "Pertanyaan?", "choices": ["A", "B"], "correct_index": 0}]},
                  teacher, expect=403)
        self.get(f"/v1/education/sessions/{session['id']}/progress", outsider, expect=404)
        self.post(f"/v1/education/sessions/{session['id']}/tutor", {"question": "Jelaskan materi ini"}, student, expect=403)
        self.post(f"/v1/education/sessions/{session['id']}/progress", {"material_completed": True}, outsider, expect=404)


    def test_tutor_and_translation_require_student_cloud_consent(self):
        teacher = self.personal("teacher-consent-education@school.test")
        student = self.personal("student-consent-education@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas Consent"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/students", {"email": "student-consent-education@school.test"}, teacher, expect=201)
        session = self.post(f"/v1/education/classes/{cl['id']}/sessions",
                            {"title": "Sesi Consent", "policy": {"translation": True, "private_tutor": True}},
                            teacher, expect=201).json
        self.post(f"/v1/education/sessions/{session['id']}/tutor",
                  {"question": "Jelaskan konsep utama"}, student, expect=403)
        translated = self.post(f"/v1/education/sessions/{session['id']}/translate",
                               {"text": "Good morning", "targetLanguage": "Indonesian"}, student, expect=403)
        self.assertEqual(translated.json["error"]["code"], "cloud_processing_disabled")

    def test_quiz_rejects_invalid_key_and_answer_count(self):
        teacher = self.personal("teacher-invalid-quiz@school.test")
        student = self.personal("student-invalid-quiz@school.test")
        cl = self.post("/v1/education/classes", {"name": "Kelas Invalid"}, teacher, expect=201).json
        self.post(f"/v1/education/classes/{cl['id']}/students", {"email": "student-invalid-quiz@school.test"}, teacher, expect=201)
        session = self.post(f"/v1/education/classes/{cl['id']}/sessions", {"title": "Sesi"}, teacher, expect=201).json
        self.post(f"/v1/education/sessions/{session['id']}/quizzes",
                  {"title": "Kuis", "questions": [{"prompt": "Pertanyaan?", "choices": ["A", "B"], "correct_index": 3}]},
                  teacher, expect=400)
        quiz = self.post(f"/v1/education/sessions/{session['id']}/quizzes",
                         {"title": "Kuis", "questions": [{"prompt": "Pertanyaan?", "choices": ["A", "B"], "correct_index": 1}]},
                         teacher, expect=201).json
        self.post(f"/v1/education/quizzes/{quiz['id']}/submit", {"answers": []}, student, expect=400)
