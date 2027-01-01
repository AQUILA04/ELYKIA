-- La bascule V2 -> V3 recalcule les parts société à partir des cotisations. Un montant qu'un
-- utilisateur a validé tel quel (statut CONFIRMED) n'avait pas de valeur figée : il changeait.
-- Il est figé comme une part ajustée. Les parts AUTO restent calculées par la règle V3.
UPDATE public.tontine_member
SET society_share_override = society_share
WHERE society_share_status = 'CONFIRMED'
  AND society_share_override IS NULL
  AND society_share IS NOT NULL;
