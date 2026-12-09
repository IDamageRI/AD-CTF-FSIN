const csrfToken = document.body.dataset.csrf;
const notice = document.getElementById("notice");

function showNotice(message, kind) {
  if (!notice) {
    return;
  }
  notice.textContent = message;
  const level = kind === "error" ? "danger" : kind || "info";
  notice.className = `alert alert-${level} shadow-sm`;
  notice.classList.remove("d-none");
}

async function postJson(url, payload) {
  const response = await fetch(url, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "X-CSRF-Token": csrfToken
    },
    body: JSON.stringify(payload)
  });
  return response.json();
}

function encodeScriptBase64(text) {
  const bytes = new Uint8Array(text.length);
  for (let index = 0; index < text.length; index += 1) {
    const code = text.charCodeAt(index);
    if (code > 0xff) {
      throw new Error("Scripts may only contain single-byte characters.");
    }
    if (code === 0x00 || code === 0x1e || code === 0x1f) {
      throw new Error("Scripts may not contain bytes 0x00, 0x1e, or 0x1f.");
    }
    bytes[index] = code;
  }
  let binary = "";
  for (const byte of bytes) {
    binary += String.fromCharCode(byte);
  }
  return btoa(binary);
}

function decodeBase64BinaryText(value) {
  return atob(value);
}

function decodeNoteRecord(record) {
  const parts = record.split("\x1f");
  if (parts.length !== 3) {
    return null;
  }
  try {
    return `${parts[0]}\x1f${parts[1]}\x1f${decodeBase64BinaryText(parts[2])}`;
  } catch (_error) {
    return null;
  }
}

function decodeScriptOutput(text) {
  return text.split("\n").map((line) => {
    for (const prefix of ["created ", "edited ", "copied "]) {
      if (!line.startsWith(prefix)) {
        continue;
      }
      const decoded = decodeNoteRecord(line.slice(prefix.length));
      return decoded ? `${prefix}${decoded}` : line;
    }
    const decoded = decodeNoteRecord(line);
    return decoded || line;
  }).join("\n");
}

function decodeRenderedOutputs() {
  for (const element of document.querySelectorAll(".note-content-b64")) {
    try {
      element.textContent = decodeBase64BinaryText(element.textContent);
    } catch (_error) {
    }
  }
  for (const element of document.querySelectorAll(".script-output")) {
    element.textContent = decodeScriptOutput(element.textContent);
  }
}

function bindCreateProcessForm() {
  const form = document.getElementById("create-process-form");
  if (!form) {
    return;
  }
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const label = form.label.value.trim();
    const result = await postJson("/api/processes", {
      label,
      timeout_seconds: Number(form.timeout_seconds.value)
    });
    if (!result.ok) {
      showNotice(result.error || "Unable to create the process.", "error");
      return;
    }
    showNotice("Process launched. Reloading layout…", "success");
    window.location.reload();
  });
}

function bindScriptForms() {
  for (const form of document.querySelectorAll(".script-form")) {
    form.addEventListener("submit", async (event) => {
      event.preventDefault();
      if (form.dataset.disabled === "true") {
        return;
      }
      const processId = form.dataset.processId;
      const output = form.parentElement.querySelector(".script-output");
      output.textContent = "Running script inside worker…";
      let scriptB64;
      try {
        scriptB64 = encodeScriptBase64(form.script.value);
      } catch (error) {
        output.textContent = error.message || "Unable to encode the script.";
        showNotice(error.message || "Unable to encode the script.", "error");
        return;
      }
      const result = await postJson(`/api/processes/${encodeURIComponent(processId)}/script`, {
        script: scriptB64
      });
      if (!result.ok) {
        output.textContent = result.error || "Script failed.";
        showNotice(result.error || "Unable to execute the script.", "error");
        return;
      }
      output.textContent = decodeScriptOutput(result.output || "Script completed without output.");
      showNotice("Script completed. Reloading layout…", "success");
      window.setTimeout(() => window.location.reload(), 400);
    });
  }
}

function bindDeleteButtons() {
  for (const button of document.querySelectorAll(".delete-process-button")) {
    button.addEventListener("click", async () => {
      const processId = button.dataset.processId;
      const result = await postJson(`/api/processes/${encodeURIComponent(processId)}/delete`, {});
      if (!result.ok) {
        showNotice(result.error || "Unable to delete the process.", "error");
        return;
      }
      showNotice("Process removed. Reloading layout…", "success");
      window.location.reload();
    });
  }
}

decodeRenderedOutputs();
bindCreateProcessForm();
bindScriptForms();
bindDeleteButtons();
