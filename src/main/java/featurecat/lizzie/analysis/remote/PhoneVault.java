package featurecat.lizzie.analysis.remote;

import featurecat.lizzie.phone.PhoneHost;
import java.io.IOException;

/** Keeps who this computer is to a paired phone in the system's credential store. */
public final class PhoneVault implements PhoneHost.Vault {
  private static final String ACCOUNT = "phone";

  @Override
  public String read() throws IOException {
    return store().read(CredentialStore.Kind.PHONE_IDENTITY, ACCOUNT).orElse(null);
  }

  @Override
  public void write(String identity) throws IOException {
    store().write(CredentialStore.Kind.PHONE_IDENTITY, ACCOUNT, identity);
  }

  private static CredentialStore store() throws IOException {
    CredentialStore store = RemoteComputeConfig.credentialStore();
    if (store == null || !store.isAvailable()) {
      throw new IOException("The system credential store is unavailable.");
    }
    return store;
  }
}
