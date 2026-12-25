package featurecat.lizzie.phone;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** A home router on this computer: it answers the search, describes itself, and opens ports. */
final class FakeRouter implements AutoCloseable {
  static final String SERVICE = "urn:schemas-upnp-org:service:WANIPConnection:1";
  static final InetAddress HOME = InetAddress.getLoopbackAddress();

  final List<String> asked = new CopyOnWriteArrayList<>();

  /** What it answers to an action: a body, or an error code. */
  final Map<String, String> answers = new ConcurrentHashMap<>();

  final Map<String, Integer> refusals = new ConcurrentHashMap<>();
  private final HttpServer pages;
  private final DatagramSocket search;
  volatile String location;

  FakeRouter() throws IOException {
    pages = HttpServer.create(new InetSocketAddress(HOME, 0), 0);
    pages.createContext("/", this::answer);
    pages.start();
    location = "http://127.0.0.1:" + pages.getAddress().getPort() + "/device/root.xml";
    search = new DatagramSocket(new InetSocketAddress(HOME, 0));
    Thread listener = new Thread(this::listen, "fake-router");
    listener.setDaemon(true);
    listener.start();
    answers.put("GetExternalIPAddress", "<NewExternalIPAddress>81.2.69.7</NewExternalIPAddress>");
    answers.put("AddPortMapping", "");
    answers.put("DeletePortMapping", "");
  }

  InetSocketAddress address() {
    return new InetSocketAddress(HOME, search.getLocalPort());
  }

  static String description(String control) {
    return "<?xml version=\"1.0\"?><root xmlns=\"urn:schemas-upnp-org:device-1-0\"><device>"
        + "<deviceType>urn:schemas-upnp-org:device:InternetGatewayDevice:1</deviceType>"
        + "<serviceList><service><serviceType>urn:schemas-upnp-org:service:Layer3Forwarding:1"
        + "</serviceType><controlURL>/other</controlURL></service></serviceList>"
        + "<deviceList><device><serviceList><service><serviceType>"
        + SERVICE
        + "</serviceType><controlURL>"
        + control
        + "</controlURL></service></serviceList></device></deviceList></device></root>";
  }

  private void listen() {
    byte[] room = new byte[2048];
    while (!search.isClosed()) {
      try {
        DatagramPacket question = new DatagramPacket(room, room.length);
        search.receive(question);
        String text = "HTTP/1.1 200 OK\r\nST: x\r\nLOCATION: " + location + "\r\n\r\n";
        byte[] answer = text.getBytes(StandardCharsets.US_ASCII);
        search.send(new DatagramPacket(answer, answer.length, question.getSocketAddress()));
      } catch (IOException closed) {
        return;
      }
    }
  }

  private void answer(HttpExchange exchange) throws IOException {
    int status = 200;
    String body;
    if (exchange.getRequestURI().getPath().equals("/device/root.xml")) {
      body = description("../control/wan");
    } else {
      String action = exchange.getRequestHeaders().getFirst("SOAPAction");
      String name = action.replaceAll(".*#|\"", "");
      String said = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      asked.add(exchange.getRequestURI().getPath() + " " + name + " " + said);
      Integer refusal = refusals.get(name);
      boolean refused = refusal != null && !said.contains("<NewLeaseDuration>0<");
      status = refused ? 500 : 200;
      body =
          "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body>"
              + (refused
                  ? "<s:Fault><detail><UPnPError><errorCode>"
                      + refusal
                      + "</errorCode><errorDescription>No</errorDescription></UPnPError></detail>"
                      + "</s:Fault>"
                  : "<u:R xmlns:u=\"" + SERVICE + "\">" + answers.get(name) + "</u:R>")
              + "</s:Body></s:Envelope>";
    }
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  @Override
  public void close() {
    pages.stop(0);
    search.close();
  }
}
