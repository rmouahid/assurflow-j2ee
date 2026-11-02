<%-- Jeton CSRF : à inclure dans chaque formulaire POST (vérifié par CsrfFilter). --%>
<input type="hidden" name="_csrf" value="${sessionScope.csrfToken}">
