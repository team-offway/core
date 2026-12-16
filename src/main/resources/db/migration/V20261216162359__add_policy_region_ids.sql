-- 정책마다 고른 대상 지역(#631).
--
-- 지역을 분류가 정하던 구조에서는 지자체 하나가 여는 혜택을 넣을 때마다 분류·태그·시드를 더하는 PR 이
-- 필요했다. LOCAL_EVENT 분류는 저장할 때 대상 지역을 함께 받고, 그 id 들을 이 컬럼에 쉼표로 적는다("12,45").
--
-- 별도 테이블이 아닌 이유는 RegionIdsConverter 주석에 있다. 지역을 분류가 정하는 정책은 NULL 이다.
ALTER TABLE policy ADD COLUMN region_ids VARCHAR(1000) NULL;
