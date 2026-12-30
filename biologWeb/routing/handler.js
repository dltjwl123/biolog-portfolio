function handler(event) {
  var request = event.request;
  if (
    request.uri === "/" ||
    request.uri === "/account-deletion" ||
    request.uri === "/account-deletion/" ||
    request.uri === "/privacy-policy" ||
    request.uri === "/privacy-policy/" ||
    request.uri === "/admin" ||
    request.uri.indexOf("/admin/") === 0
  ) {
    request.uri = "/index.html";
  }
  return request;
}
