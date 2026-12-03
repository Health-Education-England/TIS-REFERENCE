package com.transformuk.hee.tis.reference.service.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.transformuk.hee.tis.reference.api.enums.Status;
import com.transformuk.hee.tis.reference.service.Application;
import com.transformuk.hee.tis.reference.service.api.LocalOfficeResourceIntTest;
import com.transformuk.hee.tis.reference.service.model.LocalOffice;
import com.transformuk.hee.tis.reference.service.model.LocalOfficeContact;
import com.transformuk.hee.tis.reference.service.model.LocalOfficeContactType;
import com.transformuk.hee.tis.reference.service.model.TraineeType;
import java.util.UUID;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceException;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptStatementFailedException;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tests for the LocalOfficeContact clean-up migrations, run against H2.
 */
@SpringBootTest(classes = Application.class)
@Transactional
class LocalOfficeContactMigrationTest {

  private static final String MERGE_SCRIPT =
      "db/migration/common/V3.90__merge_foundation_local_office_contact_types.sql";

  private static final String BASE_CODE = "MIGRATION_TEST";
  private static final String FOUNDATION_CODE = BASE_CODE + "_FOUNDATION";

  @Autowired
  private EntityManager em;

  @Autowired
  private LocalOfficeContactRepository contactRepository;

  @Autowired
  private LocalOfficeContactTypeRepository contactTypeRepository;

  @Autowired
  private LocalOfficeRepository localOfficeRepository;

  private LocalOffice localOffice;

  @BeforeEach
  void setUp() {
    localOffice = localOfficeRepository.saveAndFlush(LocalOfficeResourceIntTest.createEntity(em));
  }

  @Test
  void mergeShouldMoveFoundationContactsToBaseContactType() {
    LocalOfficeContactType baseType = createContactType(BASE_CODE);
    LocalOfficeContactType foundationType = createContactType(FOUNDATION_CODE);
    LocalOfficeContact specialtyContact = createContact(baseType, "SPECIALTY");
    LocalOfficeContact foundationContact = createContact(foundationType, "FOUNDATION");

    runMergeScript();

    LocalOfficeContact movedContact = contactRepository.findById(foundationContact.getId())
        .orElseThrow();
    assertThat(movedContact.getContactType().getId()).isEqualTo(baseType.getId());
    assertThat(movedContact.getTraineeType().getCode()).isEqualTo("FOUNDATION");

    LocalOfficeContact unchangedContact = contactRepository.findById(specialtyContact.getId())
        .orElseThrow();
    assertThat(unchangedContact.getContactType().getId()).isEqualTo(baseType.getId());
    assertThat(unchangedContact.getTraineeType().getCode()).isEqualTo("SPECIALTY");
  }

  @Test
  void mergeShouldDeleteFoundationContactTypes() {
    LocalOfficeContactType baseType = createContactType(BASE_CODE);
    LocalOfficeContactType foundationType = createContactType(FOUNDATION_CODE);
    createContact(foundationType, "FOUNDATION");

    runMergeScript();

    assertThat(contactTypeRepository.findById(foundationType.getId())).isEmpty();
    assertThat(contactTypeRepository.findById(baseType.getId())).isPresent();
  }

  @Test
  void mergeShouldFailWhenBaseContactTypeMissing() {
    LocalOfficeContactType foundationType = createContactType(FOUNDATION_CODE);
    createContact(foundationType, "FOUNDATION");

    assertThrows(ScriptStatementFailedException.class, this::runMergeScript);
  }

  @Test
  void traineeTypeShouldBeRequired() {
    LocalOfficeContactType contactType = createContactType(BASE_CODE);

    assertThrows(PersistenceException.class, () -> em.createNativeQuery(
            "INSERT INTO LocalOfficeContact (id, localOfficeId, contactTypeId, traineeTypeId) "
                + "VALUES (?, ?, ?, NULL)")
        .setParameter(1, UUID.randomUUID().toString())
        .setParameter(2, localOffice.getUuid().toString())
        .setParameter(3, contactType.getId().toString())
        .executeUpdate());
  }

  private LocalOfficeContactType createContactType(String code) {
    LocalOfficeContactType contactType = new LocalOfficeContactType();
    contactType.setCode(code);
    contactType.setLabel(code);
    contactType.setStatus(Status.CURRENT);
    return contactTypeRepository.saveAndFlush(contactType);
  }

  private LocalOfficeContact createContact(LocalOfficeContactType contactType,
      String traineeTypeCode) {
    LocalOfficeContact contact = new LocalOfficeContact();
    contact.setLocalOffice(localOffice);
    contact.setContactType(contactType);
    contact.setTraineeType(findTraineeType(traineeTypeCode));
    contact.setContact("contact@example.com");
    return contactRepository.saveAndFlush(contact);
  }

  private TraineeType findTraineeType(String code) {
    return em.createQuery("SELECT t FROM TraineeType t WHERE t.code = :code", TraineeType.class)
        .setParameter("code", code)
        .getSingleResult();
  }

  /**
   * Run the merge migration on the test transaction's connection, so its changes are rolled back.
   */
  private void runMergeScript() {
    em.flush();
    em.unwrap(Session.class)
        .doWork(connection -> ScriptUtils.executeSqlScript(connection,
            new ClassPathResource(MERGE_SCRIPT)));
    em.clear();
  }
}
