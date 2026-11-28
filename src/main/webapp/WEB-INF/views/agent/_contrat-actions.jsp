<%--
    Zone « Actions » de la fiche contrat de l'agent (agent/contrat.jsp), selon ${contrat.statut}.
    N'affiche que les actions possibles pour ce statut ; le service revérifie toujours la transition.
    Les actions qui exigent un motif (refuser, suspendre, résilier) ouvrent un petit formulaire.
    « Modifier » mène au formulaire de modification (EN_ATTENTE : tout ; ACTIF : les garanties).
--%>
<c:set var="actionUrl" value="${ctx}/agent/contrats/${contrat.id}"/>
<%-- ${renouvelable} : calculé par ContratService.peutEtreRenouvele (actif à moins de 60 jours
     de sa fin, ou expiré, et pas déjà renouvelé). --%>
<c:if test="${renouvelable}">
    <form method="post" action="${actionUrl}/renouveler" class="mb-2">
        <%@ include file="/WEB-INF/views/common/_csrf.jsp" %>
        <button type="submit" class="btn btn-primary w-100">Renouveler</button>
    </form>
</c:if>
<c:if test="${contrat.statut == 'EN_ATTENTE' or contrat.statut == 'ACTIF'}">
    <a class="btn btn-outline-primary w-100 mb-2" href="${actionUrl}/modifier">
        ${contrat.statut == 'ACTIF' ? 'Modifier les garanties' : 'Modifier le contrat'}</a>
</c:if>
<c:choose>
    <c:when test="${contrat.statut == 'EN_ATTENTE'}">
        <form method="post" action="${actionUrl}/activer" class="mb-2">
            <%@ include file="/WEB-INF/views/common/_csrf.jsp" %>
            <button type="submit" class="btn btn-success w-100">Valider la demande</button>
        </form>
        <details class="mb-2">
            <summary class="btn btn-outline-danger w-100">Refuser la demande</summary>
            <form method="post" action="${actionUrl}/refuser" class="mt-2">
                <%@ include file="/WEB-INF/views/common/_csrf.jsp" %>
                <label for="motif-refuser" class="form-label">Motif du refus</label>
                <textarea id="motif-refuser" name="motif" class="form-control mb-2" rows="3"
                          required minlength="5" maxlength="500"></textarea>
                <button type="submit" class="btn btn-danger btn-sm">Confirmer le refus</button>
            </form>
        </details>
    </c:when>
    <c:when test="${contrat.statut == 'ACTIF'}">
        <details class="mb-2">
            <summary class="btn btn-outline-secondary w-100">Suspendre</summary>
            <form method="post" action="${actionUrl}/suspendre" class="mt-2">
                <%@ include file="/WEB-INF/views/common/_csrf.jsp" %>
                <label for="motif-suspendre" class="form-label">Motif de la suspension</label>
                <textarea id="motif-suspendre" name="motif" class="form-control mb-2" rows="3"
                          required minlength="5" maxlength="500"></textarea>
                <button type="submit" class="btn btn-secondary btn-sm">Confirmer la suspension</button>
            </form>
        </details>
        <details class="mb-2">
            <summary class="btn btn-outline-danger w-100">Résilier</summary>
            <form method="post" action="${actionUrl}/resilier" class="mt-2">
                <%@ include file="/WEB-INF/views/common/_csrf.jsp" %>
                <label for="motif-resilier-actif" class="form-label">Motif de la résiliation</label>
                <textarea id="motif-resilier-actif" name="motif" class="form-control mb-2" rows="3"
                          required minlength="5" maxlength="500"></textarea>
                <p class="small text-body-secondary">Les échéances non payées seront annulées.</p>
                <button type="submit" class="btn btn-danger btn-sm">Confirmer la résiliation</button>
            </form>
        </details>
    </c:when>
    <c:when test="${contrat.statut == 'SUSPENDU'}">
        <form method="post" action="${actionUrl}/reactiver" class="mb-2">
            <%@ include file="/WEB-INF/views/common/_csrf.jsp" %>
            <button type="submit" class="btn btn-success w-100">Réactiver</button>
        </form>
        <details class="mb-2">
            <summary class="btn btn-outline-danger w-100">Résilier</summary>
            <form method="post" action="${actionUrl}/resilier" class="mt-2">
                <%@ include file="/WEB-INF/views/common/_csrf.jsp" %>
                <label for="motif-resilier-suspendu" class="form-label">Motif de la résiliation</label>
                <textarea id="motif-resilier-suspendu" name="motif" class="form-control mb-2" rows="3"
                          required minlength="5" maxlength="500"></textarea>
                <p class="small text-body-secondary">Les échéances non payées seront annulées.</p>
                <button type="submit" class="btn btn-danger btn-sm">Confirmer la résiliation</button>
            </form>
        </details>
    </c:when>
    <c:otherwise>
        <c:if test="${not renouvelable}">
            <p class="text-body-secondary mb-0">Aucune action possible : le contrat est terminé.</p>
        </c:if>
    </c:otherwise>
</c:choose>
