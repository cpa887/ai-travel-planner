"""城市名别名：兼容“北京”和“北京市”两种常见写法。"""


def city_aliases(city: str | None) -> list[str]:
    """返回城市名的候选写法，原样在前、补/去“市”在后。

    与 Java 的 CityNameNormalizer 行为保持一致：
    1. None 或去掉首尾空白后为空，返回空列表；
    2. 以“市”结尾且长度大于 1，去掉末尾的“市”；
    3. 其余情况补一个“市”。
    """
    if city is None:
        return []

    normalized = city.strip()
    if not normalized:
        return []

    # 只处理末尾的“市”，不改名称中间的字符。
    if normalized.endswith("市") and len(normalized) > 1:
        return [normalized, normalized[:-1]]

    return [normalized, normalized + "市"]
