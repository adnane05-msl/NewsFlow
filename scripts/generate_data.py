#!/usr/bin/env python3
"""
NewsFlow - Générateur de données réalistes MongoDB (Maroc & International, en français).

Génère de manière reproductible et par lots :
  - 10 rubriques
  - 200 tags
  - 100 auteurs
  - 50 000 articles (PUBLISHED + DRAFT, featured, breaking)
  - ~100 000 commentaires (APPROVED, PENDING, REJECTED)
  - 1 administrateur initial (hash BCrypt)

Usage :
  python scripts/generate_data.py
  python scripts/generate_data.py --articles 50000 --comments 100000 --seed 42
  python scripts/generate_data.py --reset
"""

from __future__ import annotations

import argparse
import os
import random
import re
import sys
import time
import unicodedata
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import bcrypt
from bson import ObjectId
from dotenv import load_dotenv
from faker import Faker
from pymongo import MongoClient, UpdateOne
from pymongo.errors import BulkWriteError

# Chargement du .env à la racine du projet
ROOT_DIR = Path(__file__).resolve().parent.parent
load_dotenv(ROOT_DIR / ".env")

CATEGORIES_CATALOG = [
    ("Maroc & Politique", "maroc-politique", "Institutions, réformes publiques, collectivités territoriales et vie politique nationale."),
    ("Économie & Finance", "economie-finance", "Macroéconomie, Bourse de Casablanca, investissements, industrie et finances publiques."),
    ("Société", "societe", "Emploi, urbanisme, transports, justice sociale et initiatives citoyennes."),
    ("Sport", "sport", "Football national, Lions de l'Atlas, Botola Pro, compétitions africaines et sport international."),
    ("Tech & Innovation", "tech-innovation", "Startups, intelligence artificielle, transformation numérique et cybersécurité."),
    ("Culture & Médias", "culture-medias", "Cinéma, festivals, littérature, patrimoine marocain et industries créatives."),
    ("International", "international", "Géopolitique, diplomatie, Afrique, Europe, Moyen-Orient et grandes puissances."),
    ("Environnement & Énergie", "environnement-energie", "Transition énergétique, solaire, hydrogène vert, gestion de l'eau et climat."),
    ("Santé", "sante", "Système hospitalier, recherche médicale, couverture sociale et santé publique."),
    ("Éducation & Sciences", "education-sciences", "Universités, recherche scientifique, formation professionnelle et pédagogie."),
]

TAGS_CATALOG = [
    "Maroc", "Casablanca", "Rabat", "Tanger", "Marrakech", "Agadir", "Fès", "Meknès",
    "Oujda", "Laâyoune", "Dakhla", "Tétouan", "Kénitra", "Ouarzazate", "Nador", "Beni Mellal",
    "Tanger Med", "Bourse de Casablanca", "Bank Al-Maghrib", "ONCF", "LGV", "OCP", "MASEN",
    "UM6P", "Royal Air Maroc", "Port de Dakhla", "Zone franche", "Investissement", "Exportations",
    "Tourisme", "Artisanat", "Agriculture", "Pêche maritime", "Industrie automobile", "Aéronautique",
    "Textile", "Phosphates", "Hydrogène vert", "Énergie solaire", "Énergie éolienne", "Dessalement",
    "Stress hydrique", "Barrages", "Climat", "COP", "Développement durable", "Recyclage",
    "Lions de l'Atlas", "Coupe du Monde 2030", "CAN", "Botola Pro", "Wydad AC", "Raja CA",
    "AS FAR", "RS Berkane", "CAF", "FIFA", "Athlétisme", "Tennis", "Jeux Olympiques",
    "Intelligence Artificielle", "Startups", "Fintech", "Cybersécurité", "Cloud", "5G",
    "Fibre optique", "E-gouvernement", "Blockchain", "Data Centers", "Open Source", "Logiciel",
    "Diplomatie", "Union Européenne", "Afrique", "Maghreb", "CEDEAO", "ONU", "France",
    "Espagne", "États-Unis", "Chine", "Moyen-Orient", "Golfe", "Coopération Sud-Sud",
    "Commerce international", "Accord de libre-échange", "Migration", "Diaspora", "MRE",
    "Parlement", "Gouvernement", "Loi de finances", "Fiscalité", "Inflation", "Croissance",
    "PME", "Entrepreneuriat", "Microfinance", "Banques", "Assurances", "Immobilier",
    "Logement", "Aménagement urbain", "Mobilité durable", "Tramway", "Autoroutes",
    "Couverture médicale", "AMO", "Hôpitaux", "Industrie pharmaceutique", "Vaccins", "Télémédecine",
    "Prévention", "Nutrition", "Santé mentale", "Recherche clinique", "Urgences",
    "Université", "Baccalauréat", "Formation professionnelle", "OFPPT", "Bourses d'études",
    "Recherche scientifique", "Astronomie", "Biotechnologie", "Ingénierie", "Numérique éducatif",
    "Festival de Marrakech", "Cinéma marocain", "Musique", "Gnaoua", "Théâtre", "Littérature",
    "Patrimoine UNESCO", "Médina", "Musées", "Archéologie", "Gastronomie", "Médias",
    "Audiovisuel", "Presse", "Journalisme", "Réseaux sociaux", "Streaming", "Édition",
    "Justice", "Droits humains", "Protection sociale", "Emploi des jeunes", "Égalité",
    "Associations", "Solidarité", "Sécurité routière", "Consommation", "Pouvoir d'achat",
    "Énergie nucléaire", "Gazoduc", "Transition verte", "Biodiversité", "Forêts", "Océans",
    "Semiconducteurs", "Robotique", "E-commerce", "Paiement mobile", "Big Data", "DevOps",
    "Télétravail", "Smart City", "IoT", "Drones", "Spatial", "Satellites",
    "Géopolitique", "Souveraineté alimentaire", "Sécurité énergétique", "Multilatéralisme",
    "G20", "BRICS", "FMI", "Banque Mondiale", "OMC", "OCDE",
    "Mercato", "Ligue des Champions", "Basketball", "Handball", "Sports mécaniques",
    "Surf", "Golf", "E-sport", "Infrastructures sportives", "Stades",
    "Logistique", "Supply Chain", "Transport aérien", "Transport maritime", "Ports",
    "Hydrocarbures", "Bourse", "Obligations", "Cryptomonnaies", "Taux directeur",
]

MOROCCAN_FIRST_NAMES = [
    "Youssef", "Salma", "Mehdi", "Kenza", "Amine", "Nadia", "Karim", "Zineb",
    "Omar", "Imane", "Rachid", "Sara", "Hamza", "Ghita", "Tariq", "Meryem",
    "Anass", "Hajar", "Badr", "Soukaina", "Driss", "Lamia", "Adil", "Sanaa",
    "Hicham", "Fatima-Zahra", "Nabil", "Amina", "Saad", "Chaimaa", "Ilias", "Rania",
]

MOROCCAN_LAST_NAMES = [
    "Benali", "El Idrissi", "Tazi", "Berrada", "Chraibi", "Alami", "Bennani", "Lahlou",
    "Fassi-Fihri", "Kabbaj", "Sefrioui", "Zemmouri", "Mansouri", "Ouazzani", "Benslimane",
    "Chaoui", "Rais", "Kettani", "Mekouar", "El Amrani", "Touzani", "Hassani", "Boukhari",
    "Naciri", "Filali", "Belkacem", "Jaidi", "Kadiri", "Lazrak", "Skalli",
]

TOPIC_TEMPLATES: dict[str, list[str]] = {
    "maroc-politique": [
        "Réforme territoriale : les nouvelles priorités présentées à {city}",
        "Parlement : examen du projet de loi sur {subject} en commission",
        "Modernisation de l'administration : accélération des services numériques à {city}",
        "Conseil de gouvernement : nouvelles mesures pour {subject}",
        "Décentralisation et investissement public : bilan d'étape dans la région de {city}",
    ],
    "economie-finance": [
        "Bourse de Casablanca : le MASI porté par {subject} en séance",
        "Bank Al-Maghrib maintient le cap sur la stabilité des prix face à {subject}",
        "Industrie et exportations : hausse de {pct}% enregistrée à {city}",
        "Nouveaux financements stratégiques pour {subject} au Maroc",
        "Tanger Med et les chaînes logistiques : un trimestre record pour {subject}",
    ],
    "societe": [
        "Mobilité urbaine : extension des lignes de transport propre à {city}",
        "Emploi et insertion des jeunes : lancement d'un programme dédié à {subject}",
        "Protection sociale : déploiement élargi des aides directes à {city}",
        "Urbanisme durable : réaménagement des espaces publics dans le Grand {city}",
        "Pouvoir d'achat et consommation : les initiatives locales autour de {subject}",
    ],
    "sport": [
        "Lions de l'Atlas : préparation intensive avant le rendez-vous de {city}",
        "Botola Pro : victoire décisive et rebondissements lors de la journée à {city}",
        "Coupe du Monde 2030 : avancée majeure des infrastructures sportives à {city}",
        "Compétitions africaines : les clubs marocains brillent sur la scène continentale",
        "Formation des jeunes talents : nouvelles académies régionales autour de {subject}",
    ],
    "tech-innovation": [
        "Écosystème startups : levée de fonds prometteuse pour une fintech basée à {city}",
        "Intelligence artificielle : l'UM6P et des partenaires lancent un pôle sur {subject}",
        "Cybersécurité : comment les entreprises marocaines renforcent la protection de {subject}",
        "Cloud souverain et data centers : nouvel investissement technologique à {city}",
        "Transformation numérique : l'essor des paiements mobiles et de {subject}",
    ],
    "culture-medias": [
        "Patrimoine et médinas : restauration d'édifices historiques au cœur de {city}",
        "Cinéma marocain : sélection remarquée d'œuvres nationales autour de {subject}",
        "Festival de {city} : une programmation riche entre création contemporaine et tradition",
        "Industries culturelles : essor de l'édition et des plateformes dédiées à {subject}",
        "Musées et arts visuels : nouvelle exposition internationale consacrée à {subject}",
    ],
    "international": [
        "Diplomatie : renforcement du partenariat stratégique entre Rabat et {city}",
        "Coopération Afrique-Europe : sommet économique consacré à {subject}",
        "Géopolitique méditerranéenne : les enjeux sécuritaires et énergétiques à {city}",
        "Commerce mondial : recomposition des routes maritimes et impact sur {subject}",
        "Multilatéralisme : nouvelles initiatives conjointes autour de {subject}",
    ],
    "environnement-energie": [
        "Énergie renouvelable : nouvelle capacité solaire et éolienne raccordée près de {city}",
        "Hydrogène vert : signature d'accords structurants pour {subject} au Maroc",
        "Gestion de l'eau : mise en service d'une unité de dessalement stratégique à {city}",
        "Transition écologique : les industriels s'engagent pour décarboner {subject}",
        "Adaptation climatique : solutions innovantes pour préserver les ressources à {city}",
    ],
    "sante": [
        "Système hospitalier : inauguration d'un pôle de soins spécialisés à {city}",
        "Industrie pharmaceutique : souveraineté médicale et production locale de {subject}",
        "Télémédecine : déploiement de consultations connectées dans les zones rurales de {city}",
        "Recherche clinique : avancées encourageantes des équipes universitaires sur {subject}",
        "Prévention sanitaire : campagne nationale de sensibilisation autour de {subject}",
    ],
    "education-sciences": [
        "Enseignement supérieur : nouvelles filières d'ingénierie et de recherche à {city}",
        "Innovation pédagogique : intégration du numérique et de {subject} dans les lycées",
        "Recherche scientifique : publication d'une étude majeure sur {subject}",
        "Formation professionnelle : partenariat renforcé entre l'OFPPT et l'industrie à {city}",
        "Bourses et mobilité académique : opportunités élargies autour de {subject}",
    ],
}

CITIES_POOL = [
    "Casablanca", "Rabat", "Tanger", "Marrakech", "Agadir", "Fès", "Meknès",
    "Oujda", "Laâyoune", "Dakhla", "Ouarzazate", "Kénitra", "Paris", "Madrid",
    "Bruxelles", "Dakar", "Abidjan", "Genève", "Londres", "Montréal",
]

SUBJECTS_POOL = [
    "la transition énergétique", "l'investissement productif", "la souveraineté hydrique",
    "l'intelligence artificielle", "les infrastructures portuaires", "les énergies renouvelables",
    "l'inclusion financière", "la formation des talents", "la compétitivité industrielle",
    "le tourisme durable", "la logistique ferroviaire", "la recherche appliquée",
    "la santé publique", "l'économie bleue", "les exportations agricoles",
]

COMMENT_TEMPLATES = [
    "Analyse très claire et bien documentée sur un sujet essentiel pour l'avenir du pays.",
    "Les chiffres présentés montrent une dynamique encourageante, à suivre sur les prochains mois.",
    "Il serait intéressant d'avoir davantage de détails sur l'impact concret pour les PME locales.",
    "Excellente initiative si la mise en œuvre suit le calendrier annoncé par les autorités.",
    "Merci pour ce décryptage équilibré qui apporte un vrai éclairage au-delà des titres.",
    "Le volet environnemental et la question de l'eau restent selon moi prioritaires.",
    "Belle avancée pour la région, espérons que les retombées bénéficieront aussi aux jeunes diplômés.",
    "Point de vue pertinent, même si la coordination entre acteurs locaux devra être renforcée.",
    "Article complet et agréable à lire, la comparaison internationale aide beaucoup à situer l'enjeu.",
    "Sujet crucial pour {city} : le développement des infrastructures change déjà le quotidien.",
]


def slugify(text: str) -> str:
    normalized = unicodedata.normalize("NFKD", text)
    ascii_text = normalized.encode("ascii", "ignore").decode("ascii")
    slug = re.sub(r"[^a-zA-Z0-9]+", "-", ascii_text.lower()).strip("-")
    return slug or "item"


def mask_mongo_uri(uri: str) -> str:
    return re.sub(r"://([^:]+):([^@]+)@", r"://\1:***@", uri)


def confirm_reset_if_needed(args: argparse.Namespace) -> None:
    if not args.reset:
        return
    if args.confirm_reset:
        return
    print("ATTENTION : l'option --reset va supprimer toutes les données de la base 'newsflow' sur Docker (port configuré).")
    answer = input("Tapez exactement 'CONFIRMER' pour continuer : ").strip()
    if answer != "CONFIRMER":
        print("Réinitialisation annulée par l'utilisateur.")
        sys.exit(0)


def ensure_collections_and_seed_refs(
    db: Any,
    rng: random.Random,
    fake: Faker,
    target_categories: int,
    target_tags: int,
    target_authors: int,
) -> tuple[list[dict[str, Any]], list[dict[str, Any]], list[dict[str, Any]]]:
    # 1. Categories (10)
    cat_ops = []
    for name, slug, desc in CATEGORIES_CATALOG[:target_categories]:
        cat_ops.append(
            UpdateOne(
                {"slug": slug},
                {"$setOnInsert": {"_id": ObjectId(), "name": name, "slug": slug, "description": desc}},
                upsert=True,
            )
        )
    if cat_ops:
        db.categories.bulk_write(cat_ops, ordered=False)
    categories = list(db.categories.find({}))

    # 2. Tags (200)
    unique_tags: list[tuple[str, str]] = []
    seen_tag_slugs: set[str] = set()
    for tag_name in TAGS_CATALOG:
        s = slugify(tag_name)
        if s not in seen_tag_slugs:
            seen_tag_slugs.add(s)
            unique_tags.append((tag_name, s))
    idx_extra = 1
    while len(unique_tags) < target_tags:
        name = f"Dossier Spécial {idx_extra}"
        s = slugify(name)
        if s not in seen_tag_slugs:
            seen_tag_slugs.add(s)
            unique_tags.append((name, s))
        idx_extra += 1

    tag_ops = []
    for name, s in unique_tags[:target_tags]:
        tag_ops.append(
            UpdateOne(
                {"slug": s},
                {"$setOnInsert": {"_id": ObjectId(), "name": name, "slug": s}},
                upsert=True,
            )
        )
    if tag_ops:
        db.tags.bulk_write(tag_ops, ordered=False)
    tags = list(db.tags.find({}))

    # 3. Authors (100)
    author_ops = []
    desks = [c["name"] for c in categories]
    for i in range(target_authors):
        first = MOROCCAN_FIRST_NAMES[i % len(MOROCCAN_FIRST_NAMES)]
        last = MOROCCAN_LAST_NAMES[(i * 7 + i // len(MOROCCAN_FIRST_NAMES)) % len(MOROCCAN_LAST_NAMES)]
        full_name = f"{first} {last}"
        email = f"{slugify(first)}.{slugify(last)}.{i + 1:03d}@newsflow.ma"
        desk = desks[i % len(desks)]
        bio = (
            f"Journaliste spécialisé(e) en {desk} chez NewsFlow. "
            f"Couvre l'actualité marocaine et internationale depuis {rng.randint(2014, 2023)}."
        )
        avatar = f"/images/avatars/avatar-{(i % 12) + 1:02d}.svg"
        author_ops.append(
            UpdateOne(
                {"email": email},
                {
                    "$setOnInsert": {
                        "_id": ObjectId(),
                        "name": full_name,
                        "email": email,
                        "biography": bio,
                        "avatar": avatar,
                    }
                },
                upsert=True,
            )
        )
    if author_ops:
        db.authors.bulk_write(author_ops, ordered=False)
    authors = list(db.authors.find({}))

    # 4. Admin par défaut
    admin_name = os.getenv("ADMIN_DEFAULT_NAME", "Administrateur NewsFlow")
    admin_email = os.getenv("ADMIN_DEFAULT_EMAIL", "admin@newsflow.local")
    admin_password = os.environ["ADMIN_DEFAULT_PASSWORD"]
    password_hash = bcrypt.hashpw(admin_password.encode("utf-8"), bcrypt.gensalt(rounds=10)).decode("utf-8")
    db.admins.update_one(
        {"email": admin_email},
        {
            "$setOnInsert": {
                "_id": ObjectId(),
                "name": admin_name,
                "email": admin_email,
                "passwordHash": password_hash,
                "role": "ROLE_ADMIN",
            }
        },
        upsert=True,
    )

    return categories, tags, authors


def generate_article_doc(
    index: int,
    rng: random.Random,
    fake: Faker,
    categories: list[dict[str, Any]],
    tags: list[dict[str, Any]],
    authors: list[dict[str, Any]],
    now_utc: datetime,
) -> dict[str, Any]:
    category = categories[index % len(categories)]
    author = authors[rng.randrange(len(authors))]
    cat_slug = category["slug"]
    templates = TOPIC_TEMPLATES.get(cat_slug, TOPIC_TEMPLATES["international"])
    template = templates[rng.randrange(len(templates))]

    city = CITIES_POOL[rng.randrange(len(CITIES_POOL))]
    subject = SUBJECTS_POOL[rng.randrange(len(SUBJECTS_POOL))]
    pct = rng.randint(4, 38)
    title = template.format(city=city, subject=subject, pct=pct)
    # Légère variation pour richesse sémantique sans casser la lisibilité
    if index % 5 == 0:
        title = f"{title} — Édition {now_utc.year}"

    slug = f"{slugify(title)[:72]}-{index + 1:06d}"

    # 93% PUBLISHED, 7% DRAFT
    is_published = (index % 100) < 93
    status = "PUBLISHED" if is_published else "DRAFT"

    # Répartition temporelle sur les 540 derniers jours (plus dense sur les jours récents)
    if index < 500:
        age_hours = rng.randint(1, 72)
    else:
        age_hours = rng.randint(72, 540 * 24)
    created_at = now_utc - timedelta(hours=age_hours, minutes=rng.randint(0, 59))
    published_at = (created_at + timedelta(minutes=rng.randint(5, 90))) if is_published else None
    if published_at and published_at > now_utc:
        published_at = now_utc - timedelta(minutes=rng.randint(1, 30))
    updated_at = (published_at or created_at) + timedelta(minutes=rng.randint(0, 120))
    if updated_at > now_utc:
        updated_at = now_utc

    featured = is_published and (index < 25)
    breaking = is_published and (index < 8)

    # 2 à 5 tags embarqués (Extended Reference)
    chosen_tags = rng.sample(tags, k=rng.randint(2, 5))
    embedded_tags = [{"tagId": t["_id"], "name": t["name"], "slug": t["slug"]} for t in chosen_tags]
    tag_names_str = ", ".join(t["name"] for t in chosen_tags[:3])

    summary = (
        f"À {city}, les acteurs de {subject} accélèrent les projets structurants dans le secteur "
        f"{category['name'].lower()}. Décryptage des enjeux liés à {tag_names_str}."
    )

    p1 = (
        f"RABAT / {city.upper()} — L'évolution récente autour de {subject} confirme le dynamisme observé "
        f"au Maroc et sur la scène internationale. Selon les données publiées cette semaine, la progression "
        f"de {pct}% illustre l'impact des investissements engagés dans le domaine {category['name'].lower()}."
    )
    p2 = (
        f"Les observateurs soulignent que les thématiques clés ({tag_names_str}) occupent désormais une place "
        f"centrale dans les stratégies publiques et privées. {fake.paragraph(nb_sentences=3)}"
    )
    p3 = (
        f"À court terme, les experts interrogés par NewsFlow estiment que la coordination entre {city} et les "
        f"pôles économiques nationaux permettra de consolider ces résultats. {fake.paragraph(nb_sentences=3)}"
    )
    p4 = fake.paragraph(nb_sentences=3)
    content = "\n\n".join([p1, p2, p3, p4])

    # Distribution asymétrique réaliste des vues (Pareto)
    if is_published:
        if index < 200:
            view_count = rng.randint(4500, 42000)
        elif index < 3000:
            view_count = rng.randint(900, 4500)
        else:
            view_count = rng.randint(25, 900)
    else:
        view_count = 0

    cover_image = f"/images/covers/{cat_slug}-{(index % 3) + 1}.svg"

    return {
        "_id": ObjectId(),
        "title": title,
        "slug": slug,
        "summary": summary,
        "content": content,
        "coverImage": cover_image,
        "authorId": author["_id"],
        "categoryId": category["_id"],
        "tags": embedded_tags,
        "status": status,
        "featured": featured,
        "breaking": breaking,
        "viewCount": view_count,
        "createdAt": created_at,
        "publishedAt": published_at,
        "updatedAt": updated_at,
    }


def generate_comment_doc(
    article_meta: tuple[ObjectId, datetime],
    rng: random.Random,
    fake: Faker,
    now_utc: datetime,
) -> dict[str, Any]:
    article_id, pub_at = article_meta
    city = CITIES_POOL[rng.randrange(len(CITIES_POOL))]
    first = MOROCCAN_FIRST_NAMES[rng.randrange(len(MOROCCAN_FIRST_NAMES))]
    username = f"{first}_{rng.randint(10, 9999)}"
    tpl = COMMENT_TEMPLATES[rng.randrange(len(COMMENT_TEMPLATES))]
    content = tpl.format(city=city)
    if rng.random() < 0.35:
        content = f"{content} {fake.sentence(nb_words=10)}"

    roll = rng.random()
    if roll < 0.85:
        status = "APPROVED"
    elif roll < 0.95:
        status = "PENDING"
    else:
        status = "REJECTED"

    if pub_at.tzinfo is None:
        pub_at = pub_at.replace(tzinfo=timezone.utc)

    delta_seconds = max(60, int((now_utc - pub_at).total_seconds()))
    created_at = pub_at + timedelta(seconds=rng.randint(1, delta_seconds))
    if created_at > now_utc:
        created_at = now_utc

    return {
        "_id": ObjectId(),
        "articleId": article_id,
        "username": username,
        "content": content,
        "status": status,
        "createdAt": created_at,
    }


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Générateur de données MongoDB NewsFlow")
    parser.add_argument("--articles", type=int, default=50000, help="Nombre exact d'articles (défaut: 50000)")
    parser.add_argument("--authors", type=int, default=100, help="Nombre d'auteurs (défaut: 100)")
    parser.add_argument("--categories", type=int, default=10, help="Nombre de rubriques (défaut: 10)")
    parser.add_argument("--tags", type=int, default=200, help="Nombre de tags (défaut: 200)")
    parser.add_argument("--comments", type=int, default=100000, help="Nombre de commentaires (défaut: 100000)")
    parser.add_argument("--batch-size", type=int, default=2500, help="Taille des lots insert_many (défaut: 2500)")
    parser.add_argument("--seed", type=int, default=42, help="Seed reproductible (défaut: 42)")
    parser.add_argument("--reset", action="store_true", help="Réinitialiser les collections NewsFlow avant génération")
    parser.add_argument("--confirm-reset", action="store_true", help="Confirmer explicitement --reset sans invite interactive")
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    confirm_reset_if_needed(args)

    mongo_uri = os.getenv("MONGO_URI")
    db_name = os.getenv("MONGO_DATABASE", "newsflow")
    if not mongo_uri:
        print("ERREUR : MONGO_URI absent de l'environnement (.env).", file=sys.stderr)
        sys.exit(1)

    print(f"Connexion à MongoDB : {mask_mongo_uri(mongo_uri)} (base: {db_name})")
    client = MongoClient(mongo_uri, serverSelectionTimeoutMS=5000, tz_aware=True)
    client.admin.command("ping")
    db = client[db_name]

    if args.reset:
        print("Réinitialisation des collections NewsFlow (données locales sur 27017 non touchées)...")
        for col in ["comments", "articles", "authors", "categories", "tags", "admins"]:
            db[col].delete_many({})
        print("Collections vidées.")

    rng = random.Random(args.seed)
    fake = Faker("fr_FR")
    Faker.seed(args.seed)
    now_utc = datetime.now(timezone.utc)

    t0 = time.perf_counter()
    categories, tags, authors = ensure_collections_and_seed_refs(
        db, rng, fake, args.categories, args.tags, args.authors
    )
    print(f"Référentiels prêts : {len(categories)} rubriques, {len(tags)} tags, {len(authors)} auteurs.")

    # Articles
    existing_articles = db.articles.count_documents({})
    if existing_articles >= args.articles:
        print(f"[SKIP] {existing_articles} articles déjà présents (cible : {args.articles}). Aucun doublon généré.")
    else:
        to_create = args.articles - existing_articles
        print(f"Génération de {to_create} articles par lots de {args.batch_size}...")
        batch: list[dict[str, Any]] = []
        inserted_total = 0
        for idx in range(existing_articles, args.articles):
            batch.append(generate_article_doc(idx, rng, fake, categories, tags, authors, now_utc))
            if len(batch) >= args.batch_size or idx == args.articles - 1:
                try:
                    res = db.articles.insert_many(batch, ordered=False)
                    inserted_total += len(res.inserted_ids)
                except BulkWriteError as bwe:
                    inserted_total += bwe.details.get("nInserted", 0)
                batch.clear()
                if inserted_total % 10000 == 0 or idx == args.articles - 1:
                    print(f"  -> Articles insérés : {existing_articles + inserted_total}/{args.articles}")

    # Comments (ciblés uniquement sur les articles PUBLISHED)
    existing_comments = db.comments.count_documents({})
    if existing_comments >= args.comments:
        print(f"[SKIP] {existing_comments} commentaires déjà présents (cible : {args.comments}).")
    else:
        published_articles = list(
            db.articles.find({"status": "PUBLISHED"}, {"_id": 1, "publishedAt": 1})
        )
        if not published_articles:
            print("ERREUR : aucun article PUBLISHED pour associer des commentaires.", file=sys.stderr)
            sys.exit(1)

        pub_metas = [(doc["_id"], doc.get("publishedAt") or now_utc) for doc in published_articles]
        # Pondération : les 2000 premiers articles reçoivent ~40% des commentaires (trafic réaliste)
        hot_count = min(2000, len(pub_metas))
        to_create_comments = args.comments - existing_comments
        comment_batch_size = max(args.batch_size, 5000)
        print(f"Génération de {to_create_comments} commentaires par lots de {comment_batch_size}...")
        c_batch: list[dict[str, Any]] = []
        c_inserted = 0
        for i in range(to_create_comments):
            if rng.random() < 0.40:
                meta = pub_metas[rng.randrange(hot_count)]
            else:
                meta = pub_metas[rng.randrange(len(pub_metas))]
            c_batch.append(generate_comment_doc(meta, rng, fake, now_utc))
            if len(c_batch) >= comment_batch_size or i == to_create_comments - 1:
                res = db.comments.insert_many(c_batch, ordered=False)
                c_inserted += len(res.inserted_ids)
                c_batch.clear()
                if c_inserted % 25000 == 0 or i == to_create_comments - 1:
                    print(f"  -> Commentaires insérés : {existing_comments + c_inserted}/{args.comments}")

    elapsed = time.perf_counter() - t0
    print("\n=== Bilan final en base 'newsflow' ===")
    for col in ["categories", "tags", "authors", "articles", "comments", "admins"]:
        print(f"  - {col:<12}: {db[col].count_documents({})}")
    print(f"Terminé en {elapsed:.2f} secondes (seed={args.seed}).")


if __name__ == "__main__":
    main()
