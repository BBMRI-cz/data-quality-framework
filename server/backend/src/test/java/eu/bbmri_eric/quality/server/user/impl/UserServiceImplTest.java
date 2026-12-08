package eu.bbmri_eric.quality.server.user.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import eu.bbmri_eric.quality.server.common.dto.PageResponse;
import eu.bbmri_eric.quality.server.user.AuthenticationContextService;
import eu.bbmri_eric.quality.server.user.UserRole;
import eu.bbmri_eric.quality.server.user.domain.User;
import eu.bbmri_eric.quality.server.user.dto.PasswordChangeRequest;
import eu.bbmri_eric.quality.server.user.dto.UserCreateDTO;
import eu.bbmri_eric.quality.server.user.dto.UserDTO;
import eu.bbmri_eric.quality.server.user.dto.UserFilterDTO;
import eu.bbmri_eric.quality.server.user.exception.UserNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.commons.lang3.NotImplementedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Unit tests for UserServiceImpl. */
@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

  @Mock private UserRepository userRepository;
  @Mock private PasswordEncoder passwordEncoder;
  @Mock private ModelMapper modelMapper;
  @Mock private AuthenticationContextService authenticationContextService;
  @Mock private EntityManager entityManager;

  @InjectMocks private UserServiceImpl userService;

  private User testUser;
  private static final String TEST_SUBJECT_ID = "test1";
  private static final String TEST_USERNAME = "testUser";
  private static final String NEW_USERNAME = "newTestUser";
  private static final String AGENT_ID = "agent-001";

  @BeforeEach
  void setUp() {
    testUser = new User(TEST_USERNAME, TEST_SUBJECT_ID);
    testUser.setAgentId(AGENT_ID);
  }

  @Test
  @DisplayName("createBySubjectId_assignsOnlyHumanUserRole")
  void createBySubjectId_assignsOnlyHumanUserRole() {
    when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
    when(modelMapper.map(any(User.class), eq(UserDTO.class)))
        .thenReturn(new UserDTO(TEST_USERNAME, 1L));

    userService.createBySubjectId(TEST_SUBJECT_ID, TEST_USERNAME);

    ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
    verify(userRepository).save(captor.capture());
    User savedUser = captor.getValue();
    assertEquals(TEST_SUBJECT_ID, savedUser.getSubjectId());
    assertEquals(TEST_USERNAME, savedUser.getUsername());
    assertEquals(Set.of(UserRole.HUMAN_USER), savedUser.getRoles());
  }

  @Test
  @DisplayName("updateUsername_withValidData_updatesUsername")
  void updateUsername_withValidData_updatesUsername() {
    when(userRepository.findBySubjectId(TEST_SUBJECT_ID)).thenReturn(Optional.of(testUser));
    when(userRepository.save(any(User.class))).thenReturn(testUser);

    userService.updateUsername(TEST_SUBJECT_ID, NEW_USERNAME);

    verify(userRepository).findBySubjectId(TEST_SUBJECT_ID);
    verify(userRepository).save(testUser);
    assertEquals(NEW_USERNAME, testUser.getUsername());
  }

  @Test
  @DisplayName("updateUsername_withSameUsername_doesNotSave")
  void updateUsername_withSameUsername_doesNotSave() {
    when(userRepository.findBySubjectId(TEST_SUBJECT_ID)).thenReturn(Optional.of(testUser));

    userService.updateUsername(TEST_SUBJECT_ID, TEST_USERNAME);

    verify(userRepository).findBySubjectId(TEST_SUBJECT_ID);
    verify(userRepository, never()).save(any(User.class));
    assertEquals(TEST_USERNAME, testUser.getUsername());
  }

  @Test
  @DisplayName("updateUsername_withNullSubjectId_throwsIllegalArgumentException")
  void updateUsername_withNullSubjectId_throwsIllegalArgumentException() {
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class, () -> userService.updateUsername(null, NEW_USERNAME));

    assertEquals("Subject ID cannot be null or blank", exception.getMessage());
    verify(userRepository, never()).findBySubjectId(anyString());
    verify(userRepository, never()).save(any(User.class));
  }

  @Test
  @DisplayName("updateUsername_withWhitespaceSubjectId_throwsIllegalArgumentException")
  void updateUsername_withWhitespaceSubjectId_throwsIllegalArgumentException() {
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class, () -> userService.updateUsername("   ", NEW_USERNAME));

    assertEquals("Subject ID cannot be null or blank", exception.getMessage());
    verify(userRepository, never()).findBySubjectId(anyString());
    verify(userRepository, never()).save(any(User.class));
  }

  @Test
  @DisplayName("updateUsername_withNullUsername_throwsIllegalArgumentException")
  void updateUsername_withNullUsername_throwsIllegalArgumentException() {
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () -> userService.updateUsername(TEST_SUBJECT_ID, null));

    assertEquals("Username cannot be null or blank", exception.getMessage());
    verify(userRepository, never()).findBySubjectId(anyString());
    verify(userRepository, never()).save(any(User.class));
  }

  @Test
  @DisplayName("updateUsername_withBlankUsername_throwsIllegalArgumentException")
  void updateUsername_withBlankUsername_throwsIllegalArgumentException() {
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class, () -> userService.updateUsername(TEST_SUBJECT_ID, ""));

    assertEquals("Username cannot be null or blank", exception.getMessage());
    verify(userRepository, never()).findBySubjectId(anyString());
    verify(userRepository, never()).save(any(User.class));
  }

  @Test
  @DisplayName("updateUsername_withNonExistentUser_throwsUserNotFoundException")
  void updateUsername_withNonExistentUser_throwsUserNotFoundException() {
    when(userRepository.findBySubjectId(TEST_SUBJECT_ID)).thenReturn(Optional.empty());

    UserNotFoundException exception =
        assertThrows(
            UserNotFoundException.class,
            () -> userService.updateUsername(TEST_SUBJECT_ID, NEW_USERNAME));

    assertEquals("User not found with subject ID: " + TEST_SUBJECT_ID, exception.getMessage());
    verify(userRepository).findBySubjectId(TEST_SUBJECT_ID);
    verify(userRepository, never()).save(any(User.class));
  }

  @Test
  @DisplayName("updateRoles_forOtherHumanUser_replacesRoles")
  void updateRoles_forOtherHumanUser_replacesRoles() {
    User admin = adminUser();
    User human = new User("human", "subject-human");
    human.addRole(UserRole.HUMAN_USER);
    when(authenticationContextService.getCurrentUser()).thenReturn(new UserDTO("admin", 1L));
    when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
    when(userRepository.findById(2L)).thenReturn(Optional.of(human));
    when(modelMapper.map(human, UserDTO.class)).thenReturn(new UserDTO("human", 2L));

    userService.updateRoles(2L, Set.of(UserRole.HUMAN_USER, UserRole.ADMIN));

    assertEquals(Set.of(UserRole.HUMAN_USER, UserRole.ADMIN), human.getRoles());
    verify(userRepository, never()).save(any(User.class));
  }

  @Test
  @DisplayName("updateRoles_locksActorAndTargetInIdOrder")
  void updateRoles_locksActorAndTargetInIdOrder() {
    User admin = adminUser();
    User human = new User("human", "subject-human");
    human.addRole(UserRole.HUMAN_USER);
    when(authenticationContextService.getCurrentUser()).thenReturn(new UserDTO("admin", 5L));
    when(userRepository.findById(5L)).thenReturn(Optional.of(admin));
    when(userRepository.findById(2L)).thenReturn(Optional.of(human));

    userService.updateRoles(2L, Set.of(UserRole.HUMAN_USER));

    var inOrder = inOrder(entityManager);
    inOrder.verify(entityManager).refresh(human, LockModeType.PESSIMISTIC_WRITE);
    inOrder.verify(entityManager).refresh(admin, LockModeType.PESSIMISTIC_WRITE);
  }

  @Test
  @DisplayName("updateRoles_whenActorNoLongerAdmin_throwsAccessDeniedException")
  void updateRoles_whenActorNoLongerAdmin_throwsAccessDeniedException() {
    User demoted = new User("admin", "subject-admin");
    demoted.addRole(UserRole.HUMAN_USER);
    when(authenticationContextService.getCurrentUser()).thenReturn(new UserDTO("admin", 1L));
    when(userRepository.findById(1L)).thenReturn(Optional.of(demoted));

    assertThrows(
        AccessDeniedException.class,
        () -> userService.updateRoles(1L, Set.of(UserRole.HUMAN_USER, UserRole.ADMIN)));

    assertEquals(Set.of(UserRole.HUMAN_USER), demoted.getRoles());
    verify(userRepository, never()).save(any(User.class));
  }

  @Test
  @DisplayName("updateRoles_removingOwnAdminRole_throwsIllegalArgumentException")
  void updateRoles_removingOwnAdminRole_throwsIllegalArgumentException() {
    User admin = adminUser();
    when(authenticationContextService.getCurrentUser()).thenReturn(new UserDTO("admin", 1L));
    when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

    assertThrows(
        IllegalArgumentException.class,
        () -> userService.updateRoles(1L, Set.of(UserRole.HUMAN_USER)));

    assertTrue(admin.hasRole(UserRole.ADMIN));
    verify(userRepository, never()).save(any(User.class));
  }

  @Test
  @DisplayName("findAllRoles_returnsEveryRole")
  void findAllRoles_returnsEveryRole() {
    assertEquals(List.of(UserRole.values()), userService.findAllRoles());
  }

  @Test
  @DisplayName("updateRoles_withNonExistentUser_throwsUserNotFoundException")
  void updateRoles_withNonExistentUser_throwsUserNotFoundException() {
    when(authenticationContextService.getCurrentUser()).thenReturn(new UserDTO("admin", 1L));
    when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser()));
    when(userRepository.findById(42L)).thenReturn(Optional.empty());

    assertThrows(
        UserNotFoundException.class, () -> userService.updateRoles(42L, Set.of(UserRole.ADMIN)));
  }

  @Test
  @DisplayName("findBySubjectId_withExistingUser_mapsToDto")
  void findBySubjectId_withExistingUser_mapsToDto() {
    when(userRepository.findBySubjectId(TEST_SUBJECT_ID)).thenReturn(Optional.of(testUser));
    when(modelMapper.map(testUser, UserDTO.class)).thenReturn(new UserDTO(TEST_USERNAME, 7L));

    UserDTO result = userService.findBySubjectId(TEST_SUBJECT_ID);

    assertEquals(7L, result.getId());
    assertEquals(TEST_USERNAME, result.getUsername());
  }

  @Test
  @DisplayName("findBySubjectId_withUnknownSubject_throwsUserNotFoundException")
  void findBySubjectId_withUnknownSubject_throwsUserNotFoundException() {
    when(userRepository.findBySubjectId("missing")).thenReturn(Optional.empty());

    UserNotFoundException exception =
        assertThrows(UserNotFoundException.class, () -> userService.findBySubjectId("missing"));

    assertEquals("User not found with subject ID: missing", exception.getMessage());
  }

  @Test
  @DisplayName("findAll_mapsEveryUserToDto")
  void findAll_mapsEveryUserToDto() {
    User other = new User("other", "subject-2");
    when(userRepository.findAll()).thenReturn(List.of(testUser, other));
    when(modelMapper.map(testUser, UserDTO.class)).thenReturn(new UserDTO(TEST_USERNAME, 1L));
    when(modelMapper.map(other, UserDTO.class)).thenReturn(new UserDTO("other", 2L));

    List<UserDTO> result = userService.findAll();

    assertEquals(List.of(1L, 2L), result.stream().map(UserDTO::getId).toList());
  }

  @Test
  @DisplayName("findAllWithFilter_whenOrderNull_queriesAscendingSortById")
  void findAllWithFilter_whenOrderNull_queriesAscendingSortById() {
    UserFilterDTO filter = new UserFilterDTO();
    filter.setPage(2);
    filter.setSize(5);
    @SuppressWarnings("unchecked")
    Page<User> page = mock(Page.class);
    when(page.getContent()).thenReturn(List.of(testUser));
    when(page.getNumber()).thenReturn(2);
    when(page.getSize()).thenReturn(5);
    when(page.getTotalElements()).thenReturn(11L);
    when(userRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
    when(modelMapper.map(testUser, UserDTO.class)).thenReturn(new UserDTO(TEST_USERNAME, 1L));

    PageResponse<UserDTO> result = userService.findAll(filter);

    ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
    verify(userRepository).findAll(any(Specification.class), pageableCaptor.capture());
    assertEquals(Sort.by(Sort.Direction.ASC, "id"), pageableCaptor.getValue().getSort());
    assertEquals(2, pageableCaptor.getValue().getPageNumber());
    assertEquals(1, result.getContent().size());
    assertEquals(11L, result.getTotalElements());
  }

  @Test
  @DisplayName("findAllWithFilter_withUnsupportedSortField_throwsIllegalArgumentException")
  void findAllWithFilter_withUnsupportedSortField_throwsIllegalArgumentException() {
    UserFilterDTO filter = new UserFilterDTO();
    filter.setSort("password");

    IllegalArgumentException exception =
        assertThrows(IllegalArgumentException.class, () -> userService.findAll(filter));

    assertTrue(exception.getMessage().contains("Unsupported sort field: 'password'"));
    verify(userRepository, never()).findAll(any(Specification.class), any(Pageable.class));
  }

  @Test
  @DisplayName("changePassword_withWrongCurrentPassword_throwsAndKeepsPassword")
  void changePassword_withWrongCurrentPassword_throwsAndKeepsPassword() {
    testUser.setPassword("encoded-current");
    when(authenticationContextService.getCurrentUser()).thenReturn(new UserDTO(TEST_USERNAME, 1L));
    when(userRepository.findByUsername(TEST_USERNAME)).thenReturn(Optional.of(testUser));
    when(passwordEncoder.matches("wrong", "encoded-current")).thenReturn(false);

    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                userService.changePassword(
                    1L, new PasswordChangeRequest("wrong", "new-pw", "new-pw")));

    assertEquals("Current password is incorrect", exception.getMessage());
    assertEquals("encoded-current", testUser.getPassword());
    verify(passwordEncoder, never()).encode(anyString());
  }

  @Test
  @DisplayName("notYetImplementedOperations_throwNotImplementedException")
  void notYetImplementedOperations_throwNotImplementedException() {
    UserCreateDTO createDto = new UserCreateDTO("name", AGENT_ID);
    UserDTO updateDto = new UserDTO(TEST_USERNAME, 1L);

    assertThrows(NotImplementedException.class, () -> userService.create(createDto));
    assertThrows(NotImplementedException.class, () -> userService.update(1L, updateDto));
    assertThrows(NotImplementedException.class, () -> userService.count());
    assertThrows(NotImplementedException.class, () -> userService.delete(1L));
    assertThrows(NotImplementedException.class, () -> userService.exists(1L));
  }

  private User adminUser() {
    User admin = new User("admin", "subject-admin");
    admin.addRole(UserRole.HUMAN_USER);
    admin.addRole(UserRole.ADMIN);
    return admin;
  }
}
