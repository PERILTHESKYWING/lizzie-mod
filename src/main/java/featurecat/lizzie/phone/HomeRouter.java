package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.util.NetworkProxy;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.net.StandardSocketOptions;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Asks the home's router to pass one UDP port on to this computer, so the phone finds it from
 * outside as well (UPnP, which most home routers speak). Everything here waits for the router, so
 * it belongs on a thread of its own.
 */
final class HomeRouter implements Door {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** A router forgets the port after this many seconds unless it is asked again. */
  static final int LEASE = 3600;

  private static final int WAIT = 3000;
  private static final int LONGEST = 1 << 18;
  private static final int ONLY_FOREVER = 725;
  private static final Pattern LOCATION =
      Pattern.compile("^location:\\s*(\\S+)", Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
  private static final List<String> SOUGHT =
      List.of(
          "urn:schemas-upnp-org:device:InternetGatewayDevice:1",
          "urn:schemas-upnp-org:device:InternetGatewayDevice:2",
          "urn:schemas-upnp-org:service:WANIPConnection:1");

  /** The router understood the question and said no. */
  static final class Refused extends IOException {
    private static final long serialVersionUID = 1L;
    final int code;

    Refused(int code, String text) {
      super("The router refused: " + code + " " + text);
      this.code = code;
    }
  }

  private final URI control;
  private final String service;

  /** This computer's address on the router's network. */
  private final InetAddress self;

  HomeRouter(URI control, String service, InetAddress self) {
    this.control = control;
    this.service = service;
    this.self = self;
  }

  /** The router of the network {@code self} is part of, or null when none answers. */
  static HomeRouter find(InetAddress self) throws IOException {
    byte[] first = self.getAddress();
    first[3] = 1; // nearly every home router; some answer only when asked directly
    return find(
        self,
        List.of(
            new InetSocketAddress(
                InetAddress.getByAddress(
                    new byte[] {(byte) 239, (byte) 255, (byte) 255, (byte) 250}),
                1900),
            new InetSocketAddress(InetAddress.getByAddress(first), 1900)),
        WAIT);
  }

  static HomeRouter find(InetAddress self, List<InetSocketAddress> where, int wait)
      throws IOException {
    try (DatagramSocket socket = new DatagramSocket(new InetSocketAddress(self, 0))) {
      NetworkInterface card = NetworkInterface.getByInetAddress(self);
      if (card != null) socket.setOption(StandardSocketOptions.IP_MULTICAST_IF, card);
      for (String kind : SOUGHT) {
        byte[] question = question(kind);
        for (InetSocketAddress to : where) {
          try {
            socket.send(new DatagramPacket(question, question.length, to));
          } catch (IOException e) {
            LOG.debug("The router cannot be asked at {}", to, e);
          }
        }
      }
      List<URI> seen = new ArrayList<>();
      long end = System.nanoTime() + wait * 1_000_000L;
      while (true) {
        int left = (int) ((end - System.nanoTime()) / 1_000_000);
        if (left <= 0) return null;
        socket.setSoTimeout(left);
        DatagramPacket answer = new DatagramPacket(new byte[2048], 2048);
        try {
          socket.receive(answer);
        } catch (SocketTimeoutException e) {
          return null;
        }
        URI page = page(answer);
        if (page == null || seen.contains(page)) continue;
        seen.add(page);
        try {
          HomeRouter router = read(page, fetch(page, null, null), self);
          if (router != null) return router;
        } catch (IOException e) {
          LOG.debug("The description at {} cannot be read", page, e);
        }
      }
    }
  }

  private static byte[] question(String kind) {
    return ("M-SEARCH * HTTP/1.1\r\n"
            + "HOST: 239.255.255.250:1900\r\n"
            + "MAN: \"ssdp:discover\"\r\n"
            + "MX: 2\r\n"
            + "ST: "
            + kind
            + "\r\n\r\n")
        .getBytes(StandardCharsets.US_ASCII);
  }

  /**
   * Where the device that answered describes itself. Anyone on the network can answer, so only a
   * page of the very device that did is read.
   */
  private static URI page(DatagramPacket answer) {
    String text = new String(answer.getData(), 0, answer.getLength(), StandardCharsets.ISO_8859_1);
    Matcher location = LOCATION.matcher(text);
    if (!location.find()) return null;
    try {
      URI page = URI.create(location.group(1));
      boolean own = answer.getAddress().getHostAddress().equals(page.getHost());
      return own && "http".equalsIgnoreCase(page.getScheme()) ? page : null;
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /** The service in a device's description that opens ports, or null when it has none. */
  static HomeRouter read(URI page, String description, InetAddress self) throws IOException {
    Document document = parse(description);
    NodeList services = document.getElementsByTagNameNS("*", "service");
    for (int i = 0; i < services.getLength(); i++) {
      Element service = (Element) services.item(i);
      String type = text(service, "serviceType");
      if (!type.contains(":WANIPConnection:") && !type.contains(":WANPPPConnection:")) continue;
      URI control;
      try {
        control = page.resolve(text(service, "controlURL"));
      } catch (IllegalArgumentException e) {
        continue;
      }
      if (page.getHost().equals(control.getHost())) return new HomeRouter(control, type, self);
    }
    return null;
  }

  @Override
  public void open(int port) throws IOException {
    try {
      map(port, LEASE);
    } catch (Refused refused) {
      if (refused.code != ONLY_FOREVER) throw refused;
      map(port, 0);
    }
  }

  private void map(int port, int seconds) throws IOException {
    Map<String, String> words = mapping(port);
    words.put("NewInternalPort", String.valueOf(port));
    words.put("NewInternalClient", self.getHostAddress());
    words.put("NewEnabled", "1");
    words.put("NewPortMappingDescription", "Lizzie for the phone");
    words.put("NewLeaseDuration", String.valueOf(seconds));
    ask("AddPortMapping", words);
  }

  @Override
  public void close(int port) throws IOException {
    ask("DeletePortMapping", mapping(port));
  }

  private static Map<String, String> mapping(int port) {
    Map<String, String> words = new LinkedHashMap<>();
    words.put("NewRemoteHost", "");
    words.put("NewExternalPort", String.valueOf(port));
    words.put("NewProtocol", "UDP");
    return words;
  }

  @Override
  public InetAddress address() throws IOException {
    Document answer = ask("GetExternalIPAddress", Map.of());
    return ipv4(text(answer.getDocumentElement(), "NewExternalIPAddress"));
  }

  static InetAddress ipv4(String text) throws IOException {
    if (!text.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return null;
    byte[] bytes = new byte[4];
    String[] parts = text.split("\\.");
    for (int i = 0; i < 4; i++) {
      int part = Integer.parseInt(parts[i]);
      if (part > 255) return null;
      bytes[i] = (byte) part;
    }
    return InetAddress.getByAddress(bytes);
  }

  /**
   * True when the internet can reach {@code address}. Some providers give several homes one address
   * between them; the router then has one of the kinds that lead nowhere from outside.
   */
  static boolean isPublic(InetAddress address) {
    if (!(address instanceof Inet4Address)) return false;
    return !LocalAddresses.isTailnet(address)
        && address.getAddress()[0] != 0
        && !address.isSiteLocalAddress()
        && !address.isLinkLocalAddress()
        && !address.isLoopbackAddress()
        && !address.isMulticastAddress();
  }

  private Document ask(String action, Map<String, String> words) throws IOException {
    StringBuilder body =
        new StringBuilder(
            "<?xml version=\"1.0\"?>\r\n"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\""
                + " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:");
    body.append(action).append(" xmlns:u=\"").append(service).append("\">");
    words.forEach(
        (name, value) ->
            body.append('<')
                .append(name)
                .append('>')
                .append(value)
                .append("</")
                .append(name)
                .append('>'));
    body.append("</u:").append(action).append("></s:Body></s:Envelope>");
    return parse(fetch(control, "\"" + service + "#" + action + "\"", body.toString()));
  }

  /** Reads a page, or posts {@code body} as {@code action} when there is one. */
  private static String fetch(URI page, String action, String body) throws IOException {
    HttpURLConnection line = (HttpURLConnection) NetworkProxy.openHomeConnection(page.toURL());
    line.setConnectTimeout(WAIT);
    line.setReadTimeout(WAIT);
    line.setInstanceFollowRedirects(false);
    try {
      if (body != null) {
        line.setRequestMethod("POST");
        line.setDoOutput(true);
        line.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
        line.setRequestProperty("SOAPAction", action);
        line.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
      }
      int status = line.getResponseCode();
      try (InputStream in = status == 200 ? line.getInputStream() : line.getErrorStream()) {
        String text = in == null ? "" : new String(in.readNBytes(LONGEST), StandardCharsets.UTF_8);
        if (status == 200) return text;
        throw refused(status, text);
      }
    } finally {
      line.disconnect();
    }
  }

  private static IOException refused(int status, String text) {
    try {
      Element answer = parse(text).getDocumentElement();
      String code = text(answer, "errorCode");
      if (code.matches("\\d{1,6}")) {
        return new Refused(Integer.parseInt(code), text(answer, "errorDescription"));
      }
    } catch (IOException notAnAnswer) {
      LOG.debug("The router's refusal cannot be read", notAnAnswer);
    }
    return new IOException("The router answered " + status);
  }

  /** The words of the first {@code name} inside {@code element}, or "". */
  private static String text(Element element, String name) {
    NodeList found = element.getElementsByTagNameNS("*", name);
    Node first = found.getLength() == 0 ? null : found.item(0);
    return first == null ? "" : first.getTextContent().strip();
  }

  private static Document parse(String xml) throws IOException {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultInstance();
      factory.setNamespaceAware(true);
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setExpandEntityReferences(false);
      var builder = factory.newDocumentBuilder();
      builder.setErrorHandler(new DefaultHandler()); // the usual one writes to the console
      return builder.parse(new ByteArrayInputStream(xml.strip().getBytes(StandardCharsets.UTF_8)));
    } catch (ParserConfigurationException | SAXException e) {
      throw new IOException("The router's answer is no XML", e);
    }
  }
}
