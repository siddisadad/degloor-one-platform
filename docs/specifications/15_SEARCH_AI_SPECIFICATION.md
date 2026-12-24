# Search & AI Architecture
## DEGLOOR ONE v1.0

## MVP Search
Use structured search over:
- Businesses
- Products
- Categories
- Services

Filters:
- City/area
- Category
- Availability
- Rating
- Price where applicable

## Future AI
Natural-language queries should translate into safe structured searches.

Example:
“Find a plumber near Gandhi Nagar available today.”

AI pipeline:
User query → intent extraction → authorized search → result ranking → response.

## AI Safety Rules
- Never invent availability.
- Never invent prices.
- Never claim a business is verified unless the database says so.
- Distinguish platform facts from recommendations.
- Log AI actions where appropriate.
