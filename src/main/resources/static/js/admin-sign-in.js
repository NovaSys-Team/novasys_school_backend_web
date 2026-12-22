(function () {
    "use strict";

    var form = document.getElementById("signin-form");
    if (!form) {
        return;
    }

    var emailInput = form.querySelector("#email");
    var passwordInput = form.querySelector("#password");
    var emailError = form.querySelector("#email-error");
    var passwordError = form.querySelector("#password-error");
    var status = form.querySelector("#form-status");
    var forgot = form.querySelector("#forgot-link");

    var EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

    function setFieldError(field, message) {
        var wrap = field.closest(".field");
        if (!wrap) {
            return;
        }
        var errorEl = wrap.querySelector(".field__error");
        if (message) {
            wrap.classList.add("is-invalid");
            field.setAttribute("aria-invalid", "true");
            if (errorEl) {
                errorEl.textContent = message;
            }
        } else {
            wrap.classList.remove("is-invalid");
            field.removeAttribute("aria-invalid");
            if (errorEl) {
                errorEl.textContent = "";
            }
        }
    }

    function setStatus(message, tone) {
        if (!status) {
            return;
        }
        status.textContent = message || "";
        if (tone) {
            status.setAttribute("data-tone", tone);
        } else {
            status.removeAttribute("data-tone");
        }
    }

    function validate() {
        var ok = true;
        var email = emailInput.value.trim();
        var password = passwordInput.value;

        if (!email) {
            setFieldError(emailInput, "Enter your work email.");
            ok = false;
        } else if (!EMAIL_RE.test(email)) {
            setFieldError(emailInput, "That email address doesn't look right.");
            ok = false;
        } else {
            setFieldError(emailInput, "");
        }

        if (!password) {
            setFieldError(passwordInput, "Enter your password.");
            ok = false;
        } else {
            setFieldError(passwordInput, "");
        }

        return ok;
    }

    form.addEventListener("submit", function (event) {
        event.preventDefault();
        setStatus("", null);

        if (!validate()) {
            setStatus("Please fix the highlighted fields.", "error");
            var firstInvalid = form.querySelector(".field.is-invalid .field__input");
            if (firstInvalid) {
                firstInvalid.focus();
            }
            return;
        }

        // No authentication yet: nothing is sent or stored, and any valid input is accepted.
        window.location.assign(form.dataset.successUrl);
    });

    [emailInput, passwordInput].forEach(function (input) {
        input.addEventListener("input", function () {
            if (input.closest(".field").classList.contains("is-invalid")) {
                setFieldError(input, "");
            }
            if (status && status.textContent) {
                setStatus("", null);
            }
        });
    });

    if (forgot) {
        forgot.addEventListener("click", function () {
            setStatus("Password recovery isn't available yet.", "info");
        });
    }
})();
