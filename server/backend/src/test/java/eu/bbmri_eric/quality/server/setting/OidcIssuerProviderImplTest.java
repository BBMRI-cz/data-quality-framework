package eu.bbmri_eric.quality.server.setting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OidcIssuerProviderImplTest {

  private SettingService settingService;
  private OidcIssuerProviderImpl provider;

  @BeforeEach
  void setUp() {
    settingService = mock(SettingService.class);
    provider = new OidcIssuerProviderImpl(settingService);
  }

  @Test
  void getIssuerUri_doesNotLoadSettingsUntilFirstAccess() {
    when(settingService.getOidcSettings()).thenReturn(settings("https://idp.example.test"));
    verifyNoInteractions(settingService);

    provider.getIssuerUri();

    verify(settingService).getOidcSettings();
  }

  @Test
  void getIssuerUri_withConfiguredAuthority_returnsAndCachesIt() {
    when(settingService.getOidcSettings()).thenReturn(settings("https://idp.example.test"));

    String first = provider.getIssuerUri();
    String second = provider.getIssuerUri();

    assertEquals("https://idp.example.test", first);
    assertEquals(first, second);
    verify(settingService, times(1)).getOidcSettings();
  }

  @Test
  void getIssuerUri_withBlankAuthority_returnsNull() {
    when(settingService.getOidcSettings()).thenReturn(settings("   "));

    assertNull(provider.getIssuerUri());
  }

  @Test
  void getIssuerUri_withNullAuthority_returnsNull() {
    when(settingService.getOidcSettings()).thenReturn(settings(null));

    assertNull(provider.getIssuerUri());
  }

  @Test
  void getIssuerUri_withNoSettingsReturned_returnsNull() {
    when(settingService.getOidcSettings()).thenReturn(null);

    assertNull(provider.getIssuerUri());
  }

  @Test
  void getIssuerUri_whenSettingsLookupFails_returnsNull() {
    when(settingService.getOidcSettings()).thenThrow(new IllegalStateException("db down"));

    assertNull(provider.getIssuerUri());
  }

  @Test
  void clearCache_forcesReloadWithUpdatedAuthority() {
    when(settingService.getOidcSettings())
        .thenReturn(settings("https://old.test"))
        .thenReturn(settings("https://new.test"));
    assertEquals("https://old.test", provider.getIssuerUri());

    provider.clearCache();

    assertEquals("https://new.test", provider.getIssuerUri());
    verify(settingService, times(2)).getOidcSettings();
  }

  private static OidcSettingsDTO settings(String authority) {
    OidcSettingsDTO dto = new OidcSettingsDTO();
    dto.setOidcAuthority(authority);
    return dto;
  }
}
