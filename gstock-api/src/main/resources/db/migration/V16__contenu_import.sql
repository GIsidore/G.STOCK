-- V16 (J7) : le contenu du fichier importe est conserve avec son empreinte (RG-IMP-001 et 005).
-- La simulation et l'execution pouvant avoir lieu dans deux requetes distinctes, le rapport par
-- ligne reste reproductible sans faire confiance a un etat memoire du serveur.
ALTER TABLE import_fichier ADD COLUMN contenu TEXT NOT NULL DEFAULT '';
