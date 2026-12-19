-- Synthetic data inserted inside each rollback-only test transaction.
INSERT INTO user (id, user_name) VALUES
  ('ua', 'alice'), ('ub', 'bob'), ('ut', 'tech'), ('uo', 'other-tech'), ('um', 'manager');
INSERT INTO role (name) VALUES ('TECHNICIAN');
INSERT INTO user_roles (user_id, roles_name) VALUES
  ('ua', 'EMPLOYEE'), ('ub', 'EMPLOYEE'), ('ut', 'TECHNICIAN'), ('uo', 'TECHNICIAN'), ('um', 'ADMIN');
INSERT INTO device (id, product_name, quantity) VALUES ('d1', 'Test laptop', 4);

INSERT INTO request_borrow (id, user_id, device_id, borrow_date, borrow_reason) VALUES
  ('ba', 'ua', 'd1', '2026-01-10 09:00:00', 'A'),
  ('bb', 'ub', 'd1', '2026-01-11 10:00:00', 'B'),
  ('pa', 'ua', 'd1', '2026-01-12 10:00:00', 'A pending'),
  ('pb', 'ub', 'd1', '2026-01-13 10:00:00', 'B pending');
INSERT INTO approval (id, user_id, device_id, request_borrow_id, status, type, request_date) VALUES
  ('aa', 'ua', 'd1', 'ba', 'APPROVED', 'REQUEST_BORROW', '2026-01-10 09:00:00'),
  ('ab', 'ub', 'd1', 'bb', 'APPROVED', 'REQUEST_BORROW', '2026-01-11 10:00:00'),
  ('apa', 'ua', 'd1', 'pa', 'PENDING', 'REQUEST_BORROW', '2026-01-12 10:00:00'),
  ('apb', 'ub', 'd1', 'pb', 'PENDING', 'REQUEST_BORROW', '2026-01-13 10:00:00');
INSERT INTO history (id, user_id, device_id, request_borrow_id, approval_id, borrow_date) VALUES
  ('ha', 'ua', 'd1', 'ba', 'aa', '2026-01-10 09:00:00'),
  ('hb', 'ub', 'd1', 'bb', 'ab', '2026-01-11 10:00:00'),
  ('hpa', 'ua', 'd1', 'pa', 'apa', '2026-01-12 10:00:00'),
  ('hpb', 'ub', 'd1', 'pb', 'apb', '2026-01-13 10:00:00');
INSERT INTO notification (id, user_id, approval_id, notification_date, content, is_read) VALUES
  ('na', 'ua', 'aa', '2026-01-10 09:10:00', 'For Alice', false),
  ('nb', 'ub', 'ab', '2026-01-11 10:10:00', 'For Bob', false);
