-- Every contact has a trainee type after V3.90 and the service requires one for new contacts.
ALTER TABLE `LocalOfficeContact` MODIFY `traineeTypeId` varchar(36) NOT NULL;
