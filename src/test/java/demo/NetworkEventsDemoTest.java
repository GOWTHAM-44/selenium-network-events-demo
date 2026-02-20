package demo; 

 

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.devtools.Command;
import org.openqa.selenium.devtools.DevTools;
import org.openqa.selenium.devtools.v144.network.Network;
import org.openqa.selenium.devtools.v144.network.model.RequestId;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test; 

 

public class NetworkEventsDemoTest { 

 

    private ChromeDriver driver; 

    private JavascriptExecutor js; 

 

    // Store request start time and URL by requestId 

    private final Map<RequestId, Long> startTimeMs = new ConcurrentHashMap<>(); 

    private final Map<RequestId, String> urlById = new ConcurrentHashMap<>(); 

    private final Map<RequestId, Integer> statusById = new ConcurrentHashMap<>(); 

 

    // Counters for summary 

    private final AtomicInteger totalRequests = new AtomicInteger(0); 

    private final AtomicInteger totalResponses = new AtomicInteger(0); 

    private final AtomicInteger totalFailed = new AtomicInteger(0); 

    private final AtomicLong totalBytes = new AtomicLong(0); 

 

    @BeforeMethod 

    public void setup() { 

        ChromeOptions options = new ChromeOptions(); 

        options.addArguments("--start-maximized"); 

        // options.addArguments("--headless=new"); // optional for CI 

 

        driver = new ChromeDriver(options); 

        js = driver; 

    } 

 

    @Test 

    public void captureNetworkEvents_whileLoadingPage() throws Exception { 

 

        // 1) Start DevTools session 

        DevTools devTools = driver.getDevTools(); 

        devTools.createSession(); 

 

        // 2) Enable Network tracking (use raw command -> avoids Optional signature issues) 

        devTools.send(new Command<>("Network.enable", new HashMap<>())); 

 

        // Optional: disable cache so you see more requests clearly 

        Map<String, Object> cacheParams = new HashMap<>(); 

        cacheParams.put("cacheDisabled", true); 

        devTools.send(new Command<>("Network.setCacheDisabled", cacheParams)); 

 

        // 3) LISTENERS (Network Events) 

 

        // A) Request event: when a request is sent 

        devTools.addListener(Network.requestWillBeSent(), event -> { 

            totalRequests.incrementAndGet(); 

 

            RequestId id = event.getRequestId(); 

            String url = event.getRequest().getUrl(); 

            String method = event.getRequest().getMethod(); 

 

            startTimeMs.put(id, System.currentTimeMillis()); 

            urlById.put(id, url); 

 

            System.out.println("[REQUEST ] " + method + "  " + url); 

        }); 

 

        // B) Response event: when response headers are received (status code available here) 

        devTools.addListener(Network.responseReceived(), event -> { 

            totalResponses.incrementAndGet(); 

 

            RequestId id = event.getRequestId(); 

            int status = event.getResponse().getStatus(); 

            String mime = event.getResponse().getMimeType(); 

 

            statusById.put(id, status); 

 

            System.out.println("[RESPONSE] " + status + " (" + mime + ")  " + event.getResponse().getUrl()); 

        }); 

 

        // C) Loading finished: request completed (bytes and total time) 

        devTools.addListener(Network.loadingFinished(), event -> { 

            RequestId id = event.getRequestId(); 

 

            long end = System.currentTimeMillis(); 

            Long start = startTimeMs.remove(id); 

            String url = urlById.getOrDefault(id, "unknown"); 

            int status = statusById.getOrDefault(id, -1); 

 

            // encodedDataLength is how many bytes were received 

            Number encoded = event.getEncodedDataLength();
            double bytes = encoded.doubleValue(); // double in CDP 

            totalBytes.addAndGet((long) bytes); 

 

            if (start != null) { 

                long timeTaken = end - start; 

                System.out.println("[DONE   ] " + status + "  " + timeTaken + " ms  " 

                        + String.format("%.1f KB", bytes / 1024.0) + "  " + url); 

            } 

        }); 

 

        // D) Loading failed: request failed (DNS, blocked, timeout, etc.) 

        devTools.addListener(Network.loadingFailed(), event -> { 

            totalFailed.incrementAndGet(); 

            System.out.println("[FAILED ] " + event.getErrorText() + "  requestId=" + event.getRequestId()); 

        }); 

 

        // 4) Open website (your demo URL) 

        String url = "https://the-internet.herokuapp.com/?t=" + System.currentTimeMillis(); 

        driver.get(url); 

 

        // 5) Wait for page to load + extra time for network events to finish 

        waitForDocumentReady(); 

        Thread.sleep(2000); // simple for freshers (so they see events clearly) 

 

        // 6) Print summary 

        System.out.println("\n========= NETWORK SUMMARY ========="); 

        System.out.println("Total Requests : " + totalRequests.get()); 

        System.out.println("Total Responses: " + totalResponses.get()); 

        System.out.println("Failed Requests: " + totalFailed.get()); 

        System.out.println("Total Download : " + String.format("%.2f MB", totalBytes.get() / (1024.0 * 1024.0))); 

        System.out.println("==================================="); 

    } 

 

    private void waitForDocumentReady() { 

        long end = System.currentTimeMillis() + Duration.ofSeconds(30).toMillis(); 

        while (System.currentTimeMillis() < end) { 

            String state = (String) js.executeScript("return document.readyState"); 

            if ("complete".equals(state)) return; 

            try { Thread.sleep(200); } catch (InterruptedException ignored) {} 

        } 

    } 

 

    @AfterMethod(alwaysRun = true) 

    public void tearDown() { 

        if (driver != null) driver.quit(); 

    } 

} 