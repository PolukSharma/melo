package com.melo.browser;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

/**
 * Browser group (TC-05 and TC-07): wrong-password error, then log out and press Back.
 *
 * <pre>
 * mvn test -Dgroups=browser -Dmelo.loginUrl=http://localhost:8080/melo/login.html \
 *     -Dmelo.rankingUrl=http://localhost:8080/melo/ranking.html \
 *     -Dmelo.testUser=alice -Dmelo.testPassword=Melo2026
 * </pre>
 *
 * The tests are skipped, not failed, when a -D setting is missing. Add -Dmelo.headless=false to
 * watch the browser.
 */
@Tag("browser")
class MeloBrowserTest {

    private WebDriver driver;
    private WebDriverWait wait;
    private String loginUrl;
    private String rankingUrl;
    private String user;
    private String password;

    @BeforeEach
    void start() {
        loginUrl = System.getProperty("melo.loginUrl");
        rankingUrl = System.getProperty("melo.rankingUrl");
        user = System.getProperty("melo.testUser");
        password = System.getProperty("melo.testPassword");
        Assumptions.assumeTrue(loginUrl != null && rankingUrl != null && user != null && password != null,
                "Set -Dmelo.loginUrl, -Dmelo.rankingUrl, -Dmelo.testUser and -Dmelo.testPassword");
        ChromeOptions options = new ChromeOptions();
        if (!"false".equalsIgnoreCase(System.getProperty("melo.headless"))) {
            options.addArguments("--headless=new");
        }
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    @AfterEach
    void stop() {
        if (driver != null) {
            driver.quit();
        }
    }

    private void logIn(String username, String pass) {
        driver.get(loginUrl);
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("#auth-form [type='submit']")));
        driver.findElement(By.id("username")).sendKeys(username);
        driver.findElement(By.id("password")).sendKeys(pass);
        driver.findElement(By.cssSelector("#auth-form [type='submit']")).click();
    }

    @Test
    @DisplayName("TC-05: a wrong password shows the error and stays on the login page")
    void wrongPasswordShowsError() {
        logIn(user, password + "-wrong");
        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.id("form-message"), "Invalid username or password."));
        assertTrue(driver.getCurrentUrl().contains("login.html"));
    }

    @Test
    @DisplayName("TC-07: after Log out, the Back button shows the login page, not the ranking page")
    void backAfterLogoutShowsLogin() {
        logIn(user, password);
        wait.until(ExpectedConditions.urlContains("ranking.html"));
        wait.until(ExpectedConditions.elementToBeClickable(By.id("logoutButton"))).click();
        wait.until(ExpectedConditions.urlContains("login.html"));
        driver.navigate().back();
        wait.until(ExpectedConditions.urlContains("login.html"));
        assertFalse(driver.getCurrentUrl().contains("ranking.html"));
    }
}
