insert into checkout.product(code,physical) values
  ('NEW_REGISTRATION',false),
  ('REGISTRATION_UPDATE',false),
  ('RENEWAL',false),
  ('PAPER_CERTIFICATE',true),
  ('NOTICE_LABELS_SHEET',true),
  ('DUPLICATE_WORK_DIGITAL',false),
  ('DUPLICATE_WORK_CD',true),
  ('DUPLICATE_WORK_USB',true),
  ('STANDARD_TRANSFER',false) on conflict do nothing;
