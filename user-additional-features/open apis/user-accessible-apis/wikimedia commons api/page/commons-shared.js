// What the Wikimedia Commons search boxes share (an open API of its own, 2026-12-03).
const cmLicence = (x) => x.license === "cc0" ? "CC0" : x.license === "pd" ? "Public domain" : x.license_name || x.license.toUpperCase();
