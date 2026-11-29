
"use strict";

(function () {
    const panel = document.querySelector("#reviewModerationPanel");
    if (!panel) {
        return;
    }

    const reviewId = panel.dataset.reviewId;
    const currentStatusElement = document.querySelector("#currentStatus");
    const feedbackRegion = document.querySelector("#moderationFeedback");
    const csrfTokenMeta = document.querySelector('meta[name="_csrf"]');
    const csrfHeaderMeta = document.querySelector('meta[name="_csrf_header"]');
    const csrfToken = csrfTokenMeta ? csrfTokenMeta.content : "";
    const csrfHeader = csrfHeaderMeta ? csrfHeaderMeta.content : "X-CSRF-TOKEN";
    const actionButtons = Array.from(panel.querySelectorAll("button[data-action]"));

    let currentStatus = panel.dataset.currentStatus;

    function showFeedback(kind, title, detail, reload) {
        feedbackRegion.replaceChildren();

        const box = document.createElement("div");
        box.className = `flash ${kind === "success" ? "flash-success" : "flash-error"}`;
        box.setAttribute("role", kind === "success" ? "status" : "alert");

        const heading = document.createElement("strong");
        heading.textContent = title;
        box.appendChild(heading);

        if (detail) {
            const text = document.createElement("p");
            text.className = "status-feedback-detail";
            text.textContent = detail;
            box.appendChild(text);
        }

        if (reload) {
            const reloadButton = document.createElement("button");
            reloadButton.type = "button";
            reloadButton.className = "btn btn-secondary btn-sm";
            reloadButton.textContent = "Reload review";
            reloadButton.addEventListener("click", () => window.location.reload());
            box.appendChild(reloadButton);
        }

        feedbackRegion.appendChild(box);
    }

    function describeProblem(payload, statusCode) {
        if (!payload || typeof payload !== "object") {
            return {
                title: "Moderation failed",
                detail: `The server returned HTTP ${statusCode}.`
            };
        }

        return {
            title: payload.title || "Moderation failed",
            detail: payload.detail || `The server returned HTTP ${statusCode}.`
        };
    }

    function updateStatusDisplay(status) {
        currentStatus = status;
        panel.dataset.currentStatus = status;

        if (currentStatusElement) {
            currentStatusElement.textContent = status;
            currentStatusElement.className = "badge";

            if (status === "APPROVED") {
                currentStatusElement.classList.add("badge-ok");
            } else if (status === "REJECTED") {
                currentStatusElement.classList.add("badge-warn");
            }
        }

        actionButtons.forEach((button) => {
            button.disabled =
                (button.dataset.action === "publish" && status === "APPROVED") ||
                (button.dataset.action === "hide" && status === "REJECTED");
        });
    }

    async function submitModeration(action, button) {
        if (!["publish", "hide"].includes(action)) {
            return;
        }

        actionButtons.forEach((item) => {
            item.disabled = true;
        });

        button.setAttribute("aria-busy", "true");

        try {
            const response = await fetch(
                `/api/admin/reviews/${encodeURIComponent(reviewId)}/${action}`,
                {
                    method: "PATCH",
                    headers: {
                        "Accept": "application/json",
                        [csrfHeader]: csrfToken
                    }
                }
            );

            let payload = null;
            try {
                payload = await response.json();
            } catch (ignored) {
                payload = null;
            }

            if (!response.ok) {
                const problem = describeProblem(payload, response.status);
                showFeedback("error", problem.title, problem.detail, true);
                return;
            }

            const newStatus = payload && payload.moderationStatus
                ? payload.moderationStatus
                : (action === "publish" ? "APPROVED" : "REJECTED");

            updateStatusDisplay(newStatus);

            showFeedback(
                "success",
                "Review updated",
                `Review #${reviewId} is now ${newStatus}.`,
                true
            );
        } catch (error) {
            showFeedback(
                "error",
                "Network error",
                "The review could not be updated. Check your connection and try again.",
                false
            );
        } finally {
            button.removeAttribute("aria-busy");

            if (currentStatus === "APPROVED" || currentStatus === "REJECTED") {
                updateStatusDisplay(currentStatus);
            } else {
                actionButtons.forEach((item) => {
                    item.disabled = false;
                });
            }
        }
    }

    actionButtons.forEach((button) => {
        button.addEventListener("click", () => {
            submitModeration(button.dataset.action, button);
        });
    });
})();
