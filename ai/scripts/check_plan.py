"""使用模拟候选景点校验本地草稿 JSON，不调用模型或数据库。"""

import argparse
from pathlib import Path

from app.modules.plan_draft.schemas import PlanDraftForm
from app.modules.plan_draft.validators import validate_candidate_spots, validate_draft_structure


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("draft", type=Path, help="完整的 PlanDraftForm JSON，候选景点 ID 为 1")
    args = parser.parse_args()
    draft = PlanDraftForm.model_validate_json(args.draft.read_bytes())
    validate_draft_structure(draft, draft.travelDays)
    validate_candidate_spots(draft, {1})
    print("草稿结构和候选景点校验通过")


if __name__ == "__main__":
    main()
