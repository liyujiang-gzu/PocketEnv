package dev.ubox.pocketenv.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Shell 参数转义单测：覆盖单引号、空格、换行与空串。 */
public class ShellTest {

  @Test
  public void quote_wrapsPlainAndSpaceValues() {
    assertEquals("'web'", Shell.quote("web"));
    assertEquals("'a b'", Shell.quote("a b"));
    assertEquals("''", Shell.quote(""));
  }

  @Test
  public void quote_escapesSingleQuote() {
    assertEquals("'it'\\''s'", Shell.quote("it's"));
  }

  @Test
  public void quote_keepsNewlineAndUnicode() {
    assertEquals("'行\n二'", Shell.quote("行\n二"));
  }
}
