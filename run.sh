#!/bin/bash

# Nettoie et supprime tous les anciens conteneurs (actifs ou arrêtés) du projet
docker compose down --remove-orphans
docker compose up -d --remove-orphans server

# Petite pause pour laisser le serveur démarrer
sleep 2

# Ouvre les terminaux pour chaque client
gnome-terminal --title="Diva (Client)" -- bash -c "docker compose run --remove-orphans --rm client-diva; exec bash"
gnome-terminal --title="Hammond (Client)" -- bash -c "docker compose run --remove-orphans --rm client-hammond; exec bash"
gnome-terminal --title="Hanzo (Client)" -- bash -c "docker compose run --remove-orphans --rm client-hanzo; exec bash"