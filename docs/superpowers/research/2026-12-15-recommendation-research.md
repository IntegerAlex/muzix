# Local recommendation and search research

Date: 2026-12-15

## Question

What is the best recommendation and search stack for a single-user, on-device,
YouTube-backed music app in Kotlin, with no server and no collective data?

## Sources

- Jannach & Ludewig, *Evaluation of Session-based Recommendation Algorithms* (2018). Item-kNN, association rules and session-kNN are strong baselines; complex models often fail to beat them on short sessions.
- *Exploiting Music Play Sequence for Music Recommendation* (IJCAI 2017). Song2vec over play sequences captures song similarity better than co-listen alone.
- Zhang et al., *Aggregating knowledge and collaborative information for sequential recommendation* (2023). Item co-occurrence (ItemCF-IUF) as an explicit signal next to sequential models.
- Gruson et al., *Carousel Personalization in Music Streaming Apps with Contextual Bandits* (2020) and McInerney et al., *Explore, Exploit, and Explain: Personalizing Explainable Recommendations with Bandits* (2018). Exploration/exploitation on slates; Thompson sampling or epsilon-greedy.
- Mehrotra et al., *Shifting Consumption towards Diverse Content* (WSDM 2021) and Carbonell & Goldstein, MMR (1998). Explicit diversification is required; pure relevance collapses into a filter bubble.
- Spotify Engineering, *Home* candidate generation + ranking; Spotify Research, *Calibrated Recommendations with Contextual Bandits* (2025). Two-stage retrieval then ranking, with calibrated exploration.
- Cormack et al., Reciprocal Rank Fusion (2009); Robertson & Zaragoza, BM25.

## What this means for a one-user local app

Collaborative filtering is not available: there is one user. Neural sequence models
(SASRec, GRU4Rec) need thousands of users to learn embeddings and would be a large
runtime for no data. What is available is the user's own play sequences, metadata,
and YouTube's related feed.

Adopted:

1. **Two-stage Home**: candidate generation (YouTube related, session neighbours,
   same channel, liked neighbours) then ranking by a small linear model.
2. **Item-to-item from sessions** (kNN/association-rule style): cosine over
   co-listened pairs, weighted by completion. Proven as the strong baseline.
3. **First-order session transitions** with time decay: "what followed this track".
4. **Online-learned ranking weights**: logistic regression on 7 features, updated
   from completion/like/skip feedback. This is the user-adaptivity part: the app
   changes its own ranking over time without a server.
5. **MMR diversification** plus a per-channel cap, so a carousel is not one artist.
6. **Epsilon-greedy source exploration**: occasionally surface a candidate from a
   source the user has not used recently, to avoid a feedback loop.
7. **Search**: BM25 over local text plus Reciprocal Rank Fusion with YouTube
   results, which is robust without score calibration.

Rejected:

- Neural sequential models and ALS: no multi-user data, heavy runtime.
- Full contextual bandit with per-arm weight vectors: too many parameters for one
  user; epsilon-greedy over sources captures most of the benefit.
- Audio embeddings: no on-device model, and metadata is enough here.

## Implementation map

- `ranking/SessionModel.kt` - decayed transition counts, persisted as a snapshot.
- `ranking/OnlineRanker.kt` - logistic regression with priors, SGD updates.
- `ranking/DiversityReranker.kt` - MMR + channel cap.
- `ranking/TextRank.kt` - BM25 and ReciprocalRankFusion.
- `ranking/Ranking.kt`, `SearchRanker.kt` - existing history score and merge.
