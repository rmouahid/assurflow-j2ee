<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<c:set var="titre" value="Statistiques"/>
<%@ include file="/WEB-INF/views/common/_entete.jsp" %>
<%--
Tableau de bord de l'agent (StatistiquesServlet).
${tableau} : TableauAgent de la période affichée ; ${valeurs.du|au} : dates saisies ; ${erreur} : période
refusée (les 12 derniers mois sont alors affichés) ; ${donneesJson} : données des graphiques, déjà en JSON
échappé par la servlet, posées telles quelles ; ${formatDate} : format des dates.
Sans JavaScript, les chiffres clés restent lisibles : ils sont écrits en HTML.
--%>
<div class="d-flex flex-wrap justify-content-between align-items-end gap-3 mb-4">
    <div>
        <h1 class="h3 mb-1">Statistiques</h1>
        <p class="text-body-secondary mb-0">
            Du ${tableau.du.format(formatDate)} au ${tableau.au.format(formatDate)}
        </p>
    </div>
    <form method="get" action="${ctx}/agent/statistiques" class="d-flex flex-wrap align-items-end gap-2">
        <div>
            <label for="du" class="form-label small mb-1">Du</label>
            <input type="date" id="du" name="du" class="form-control" value="${fn:escapeXml(valeurs.du)}">
        </div>
        <div>
            <label for="au" class="form-label small mb-1">Au</label>
            <input type="date" id="au" name="au" class="form-control" value="${fn:escapeXml(valeurs.au)}">
        </div>
        <button type="submit" class="btn btn-primary">Afficher</button>
        <a class="btn btn-outline-secondary" href="${ctx}/agent/statistiques">12 derniers mois</a>
    </form>
</div>

<c:if test="${not empty erreur}">
    <div class="alert alert-warning" role="alert">
        <c:out value="${erreur}"/> Ce sont les 12 derniers mois qui sont affichés.
    </div>
</c:if>

<div class="row row-cols-2 row-cols-lg-4 g-3 mb-4">
    <div class="col">
        <div class="card h-100">
            <div class="card-body">
                <p class="text-body-secondary small mb-1">Clients, à ce jour</p>
                <p class="h3 mb-0">${tableau.clientsTotal}</p>
            </div>
        </div>
    </div>
    <div class="col">
        <div class="card h-100">
            <div class="card-body">
                <p class="text-body-secondary small mb-1">Nouveaux clients sur la période</p>
                <p class="h3 mb-0">${tableau.nouveauxClients}</p>
            </div>
        </div>
    </div>
    <div class="col">
        <div class="card h-100">
            <div class="card-body">
                <p class="text-body-secondary small mb-1">Contrats actifs, à ce jour</p>
                <p class="h3 mb-0">${tableau.contratsActifs}</p>
            </div>
        </div>
    </div>
    <div class="col">
        <div class="card h-100">
            <div class="card-body">
                <p class="text-body-secondary small mb-1">Sinistres en cours</p>
                <p class="h3 mb-0">${tableau.sinistresEnCours}</p>
                <p class="small text-body-secondary mb-0">déclarés sur la période, pas encore décidés</p>
            </div>
        </div>
    </div>
</div>

<div class="row g-4">
    <div class="col-lg-4">
        <div class="card h-100">
            <div class="card-body">
                <h2 class="h6 card-title">Contrats par statut
                    <span class="fw-normal text-body-secondary">(aujourd'hui)</span></h2>
                <canvas id="graphique-contrats-statut" role="img" aria-label="Contrats par statut"></canvas>
            </div>
        </div>
    </div>
    <div class="col-lg-8">
        <div class="card h-100">
            <div class="card-body">
                <h2 class="h6 card-title">Contrats créés par mois</h2>
                <canvas id="graphique-contrats-mois" role="img" aria-label="Contrats créés par mois"></canvas>
            </div>
        </div>
    </div>
    <div class="col-lg-6">
        <div class="card h-100">
            <div class="card-body">
                <h2 class="h6 card-title">Sinistres déclarés, par statut</h2>
                <canvas id="graphique-sinistres-statut" role="img" aria-label="Sinistres par statut"></canvas>
            </div>
        </div>
    </div>
    <div class="col-lg-6">
        <div class="card h-100">
            <div class="card-body">
                <h2 class="h6 card-title">Sinistres déclarés, par type</h2>
                <canvas id="graphique-sinistres-type" role="img" aria-label="Sinistres par type"></canvas>
            </div>
        </div>
    </div>
    <div class="col-12">
        <div class="card">
            <div class="card-body">
                <h2 class="h6 card-title">Clients par type d'assurance
                    <span class="fw-normal text-body-secondary">(au moins un contrat actif, aujourd'hui)</span></h2>
                <canvas id="graphique-clients-type" role="img" aria-label="Clients par type d'assurance"
                        height="90"></canvas>
            </div>
        </div>
    </div>
</div>

<script type="application/json" id="donnees">${donneesJson}</script>
<script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.6/dist/chart.umd.min.js"></script>
<script>
// Les données viennent du JSON posé par la servlet ; rien n'est écrit ici par la JSP.
(function () {
    if (typeof Chart === 'undefined') {
        return; // CDN injoignable : les chiffres clés restent affichés au-dessus
    }
    var donnees = JSON.parse(document.getElementById('donnees').textContent);

    function graphique(id, type, serie, options) {
        var echelles = {
            x: { beginAtZero: true, ticks: { precision: 0 } },
            y: { beginAtZero: true, ticks: { precision: 0 } }
        };
        new Chart(document.getElementById(id), {
            type: type,
            data: {
                labels: serie.labels,
                datasets: [{ label: options.titre, data: serie.valeurs }]
            },
            options: {
                indexAxis: options.horizontal ? 'y' : 'x',
                scales: type === 'doughnut' ? {} : echelles,
                plugins: { legend: { display: type === 'doughnut', position: 'bottom' } }
            }
        });
    }

    graphique('graphique-contrats-statut', 'doughnut', donnees.contratsParStatut, { titre: 'Contrats' });
    graphique('graphique-contrats-mois', 'line', donnees.contratsParMois, { titre: 'Contrats créés' });
    graphique('graphique-sinistres-statut', 'bar', donnees.sinistresParStatut, { titre: 'Sinistres' });
    graphique('graphique-sinistres-type', 'bar', donnees.sinistresParType, { titre: 'Sinistres', horizontal: true });
    graphique('graphique-clients-type', 'bar', donnees.clientsParType, { titre: 'Clients' });
})();
</script>
<%@ include file="/WEB-INF/views/common/_pied.jsp" %>
