-- Foundation contacts are now identified by their trainee type rather than an X_FOUNDATION contact
-- type, so move them onto the base contact type X and remove the X_FOUNDATION contact types.
-- Data changes only, so this is re-runnable and the following NOT NULL change is kept separate.

-- Fill in any contacts created without a trainee type since V3.88 (same rules as V3.88).
UPDATE `LocalOfficeContact`
SET `traineeTypeId` = (SELECT `id` FROM `TraineeType` WHERE `code` = 'FOUNDATION')
WHERE `traineeTypeId` IS NULL
  AND `contactTypeId` IN (
    SELECT `id` FROM `LocalOfficeContactType` WHERE RIGHT(`code`, 11) = '_FOUNDATION'
  );

UPDATE `LocalOfficeContact`
SET `traineeTypeId` = (SELECT `id` FROM `TraineeType` WHERE `code` = 'SPECIALTY')
WHERE `traineeTypeId` IS NULL;

-- Move contacts from each X_FOUNDATION contact type to X. If X does not exist the contact type
-- becomes NULL, which the NOT NULL contactTypeId column rejects, failing the migration.
UPDATE `LocalOfficeContact` c
SET `contactTypeId` = (
  SELECT base.`id`
  FROM `LocalOfficeContactType` base
  JOIN `LocalOfficeContactType` foundation
    ON base.`code` = LEFT(foundation.`code`, CHAR_LENGTH(foundation.`code`) - 11)
  WHERE foundation.`id` = c.`contactTypeId`
)
WHERE c.`contactTypeId` IN (
  SELECT `id` FROM `LocalOfficeContactType` WHERE RIGHT(`code`, 11) = '_FOUNDATION'
);

-- fk_contact_type prevents deleting any contact type still in use.
DELETE FROM `LocalOfficeContactType` WHERE RIGHT(`code`, 11) = '_FOUNDATION';
