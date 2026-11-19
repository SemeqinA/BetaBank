package ru.coursework.onlinebank.security

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam

@Controller
class LoginController {
    @GetMapping("/login")
    fun login(request: HttpServletRequest, @RequestParam(required = false) error: String?,
              @RequestParam(required = false) disabled: String?): ResponseEntity<String> {
        val csrf = request.getAttribute(CsrfToken::class.java.name) as CsrfToken
        val message = when {
            disabled != null -> "<p role=\"alert\">Учётная запись отключена администратором.</p>"
            error != null -> "<p role=\"alert\">Неверный логин или пароль.</p>"
            else -> ""
        }
        val html = """
            <!doctype html>
            <html lang="ru">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <title>BetaBank — вход</title>
              <style>
                body { font-family: Arial, sans-serif; background: #f4f4f3; color: #17181a; margin: 0; }
                main { max-width: 380px; margin: 12vh auto; padding: 32px; background: white; border: 1px solid #e3e3e1; border-radius: 16px; box-shadow: 0 8px 30px #0001; }
                h1 { font-size: 28px; margin: 0 0 5px; }
                .subtitle { color: #73767a; font-size: 13px; margin: 0 0 26px; }
                label { display: block; margin: 18px 0 6px; }
                input:not([type=hidden]) { box-sizing: border-box; width: 100%; padding: 11px; border: 1px solid #d9d9d6; border-radius: 7px; font-size: 16px; }
                input:focus { outline: 2px solid #999; outline-offset: 1px; }
                button { width: 100%; margin-top: 22px; padding: 12px; border: 0; border-radius: 7px; background: #17181a; color: white; font-size: 16px; cursor: pointer; }
                button:hover { background: #333436; }
                [role=alert] { color: #a51e1e; }
              </style>
            </head>
            <body><main>
              <h1>BetaBank</h1>
              <p class="subtitle">Учебный онлайн-банк · вход в личный кабинет</p>
              <form method="post" action="/login">
                <label for="username">Логин</label><input id="username" name="username" autocomplete="username" required>
                <label for="password">Пароль</label><input id="password" name="password" type="password" autocomplete="current-password" required>
                <input type="hidden" name="${csrf.parameterName}" value="${csrf.token}">
                <button type="submit">Войти</button>
              </form>
              $message
            </main></body></html>
        """.trimIndent()
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html)
    }
}
