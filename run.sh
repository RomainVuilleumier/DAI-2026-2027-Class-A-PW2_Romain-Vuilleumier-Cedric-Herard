#!/bin/bash

# stops already running Project docker compose instance
docker compose down --remove-orphans
# starts the server
docker compose up -d --remove-orphans server

# Pause to let the server Start
sleep 2

# Open a Gnome Terminal for each client
gnome-terminal --title="Diva (Client)" -- bash -c "docker compose run --remove-orphans --rm client-diva; exec bash"
gnome-terminal --title="Hammond (Client)" -- bash -c "docker compose run --remove-orphans --rm client-hammond; exec bash"
gnome-terminal --title="Hanzo (Client)" -- bash -c "docker compose run --remove-orphans --rm client-hanzo; exec bash"