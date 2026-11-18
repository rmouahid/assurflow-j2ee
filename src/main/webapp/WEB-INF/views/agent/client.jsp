<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<c:set var="titre" value="Client ${client.numeroClient}"/>
<%@ include file="/WEB-INF/views/common/_entete.jsp" %>
<%--
    Fiche d'un client, agent et admin (ClientsServlet).
    ${client} (avec son utilisateur) ; ${contrats} : ses contrats, avec leur type ;
    ${sinistres} : ses sinistres, avec leur contrat ; ${formatDate} : format des dates.
--%>
<fmt:setLocale value="fr_FR"/>
<p class="mb-3"><a href="${ctx}/agent/clients">← Clients</a></p>

<div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
    <h1 class="h3 mb-0"><c:out value="${client.utilisateur.prenom} ${client.utilisateur.nom}"/>
        <span class="text-body-secondary fs-6"><c:out value="${client.numeroClient}"/></span></h1>
    <a class="btn btn-primary" href="${ctx}/agent/contrats/nouveau?client=${client.id}">Créer un contrat pour ce client</a>
</div>

<div class="card mb-4">
    <div class="card-body">
        <h2 class="h5 card-title">Coordonnées</h2>
        <dl class="row mb-0">
            <dt class="col-sm-3">Numéro client</dt>
            <dd class="col-sm-9"><c:out value="${client.numeroClient}"/></dd>
            <dt class="col-sm-3">E-mail</dt>
            <dd class="col-sm-9"><c:out value="${client.utilisateur.email}"/></dd>
            <dt class="col-sm-3">Téléphone</dt>
            <dd class="col-sm-9"><c:out value="${empty client.utilisateur.telephone ? '—' : client.utilisateur.telephone}"/></dd>
            <dt class="col-sm-3">Adresse</dt>
            <dd class="col-sm-9"><c:out value="${client.adresse}, ${client.codePostal} ${client.ville}"/></dd>
            <dt class="col-sm-3">Date de naissance</dt>
            <dd class="col-sm-9">${client.dateNaissance.format(formatDate)}</dd>
            <dt class="col-sm-3">Inscrit le</dt>
            <dd class="col-sm-9">${client.utilisateur.dateCreation.format(formatDate)}</dd>
        </dl>
    </div>
</div>

<h2 class="h5">Contrats</h2>
<c:choose>
    <c:when test="${empty contrats}">
        <p class="text-body-secondary">Ce client n'a aucun contrat.</p>
    </c:when>
    <c:otherwise>
        <div class="table-responsive mb-4">
            <table class="table align-middle">
                <thead>
                <tr>
                    <th scope="col">Numéro</th>
                    <th scope="col">Type</th>
                    <th scope="col">Statut</th>
                    <th scope="col">Début</th>
                    <th scope="col">Fin</th>
                    <th scope="col" class="text-end">Prime</th>
                </tr>
                </thead>
                <tbody>
                <c:forEach var="contrat" items="${contrats}">
                    <tr>
                        <td><a href="${ctx}/agent/contrats/${contrat.id}"><c:out value="${contrat.numero}"/></a></td>
                        <td><c:out value="${contrat.typeAssurance.nom}"/></td>
                        <td>
                            <c:set var="statut" value="${contrat.statut}"/>
                            <%@ include file="/WEB-INF/views/common/_statut-contrat.jsp" %>
                        </td>
                        <td class="text-nowrap">${contrat.dateDebut.format(formatDate)}</td>
                        <td class="text-nowrap">${contrat.dateFin.format(formatDate)}</td>
                        <td class="text-end text-nowrap"><fmt:formatNumber value="${contrat.prime}" minFractionDigits="2"
                                                                           maxFractionDigits="2"/> €</td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </c:otherwise>
</c:choose>

<h2 class="h5">Sinistres</h2>
<c:choose>
    <c:when test="${empty sinistres}">
        <p class="text-body-secondary">Ce client n'a déclaré aucun sinistre.</p>
    </c:when>
    <c:otherwise>
        <div class="table-responsive">
            <table class="table align-middle">
                <thead>
                <tr>
                    <th scope="col">Numéro</th>
                    <th scope="col">Contrat</th>
                    <th scope="col">Déclaré le</th>
                    <th scope="col">Statut</th>
                </tr>
                </thead>
                <tbody>
                <c:forEach var="s" items="${sinistres}">
                    <tr>
                        <td><a href="${ctx}/agent/sinistres/${s.id}"><c:out value="${s.numero}"/></a></td>
                        <td><c:out value="${s.contrat.numero}"/></td>
                        <td class="text-nowrap">${s.dateDeclaration.format(formatDate)}</td>
                        <td>
                            <c:choose>
                                <c:when test="${s.statut == 'DECLARE'}"><span class="badge text-bg-info">Déclaré</span></c:when>
                                <c:when test="${s.statut == 'EN_ANALYSE'}"><span class="badge text-bg-warning">En analyse</span></c:when>
                                <c:when test="${s.statut == 'ACCEPTE'}"><span class="badge text-bg-success">Accepté</span></c:when>
                                <c:when test="${s.statut == 'REFUSE'}"><span class="badge text-bg-danger">Refusé</span></c:when>
                                <c:when test="${s.statut == 'INDEMNISE'}"><span class="badge text-bg-primary">Indemnisé</span></c:when>
                                <c:otherwise><c:out value="${s.statut}"/></c:otherwise>
                            </c:choose>
                        </td>
                    </tr>
                </c:forEach>
                </tbody>
            </table>
        </div>
    </c:otherwise>
</c:choose>
<%@ include file="/WEB-INF/views/common/_pied.jsp" %>
