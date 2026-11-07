import streamlit as st

st.set_page_config(
    page_title="CacheMorph",
    page_icon="",
    layout="wide"
)

st.title("CacheMorph")

st.subheader(
    "Workload-Aware Adaptive Cache Replacement "
    "for Changing Access Patterns"
)

st.write(
    """
    CacheMorph is a Java-based in-memory caching system
    designed to adapt its replacement strategy to changing
    data access patterns.

    It aims to select suitable cache replacement policies
    based on workload behaviour while minimizing unnecessary
    policy switches and transition overhead.
    """
)

st.divider()

st.markdown("### Replacement Policies")

st.markdown("FIFO · LRU · LFU")

st.markdown("### Technology")

st.markdown("Java 21 · Maven · JUnit 5 · Streamlit · Plotly")

st.info("Project under development. Cache engine integration is pending.")
