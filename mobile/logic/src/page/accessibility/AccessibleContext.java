package page.accessibility;

public abstract class AccessibleContext {
  private String name;

  public void setAccessibleName(String name) {
    this.name = name;
  }

  public String getAccessibleName() {
    return name;
  }

  public void setAccessibleDescription(String text) {}
}
