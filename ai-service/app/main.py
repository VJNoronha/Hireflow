import re
import spacy
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from typing import List, Optional
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import cosine_similarity

# Load Spacy model for NLP operations
try:
    nlp = spacy.load("en_core_web_sm")
except OSError:
    # Fallback in case the model is not loaded yet
    nlp = None

app = FastAPI(
    title="HireFlow AI Service",
    description="FastAPI service for resume parsing, skills extraction, and applicant evaluation.",
    version="1.0.0"
)

# Standard list of technical skills to scan for in resume text
TECH_SKILLS_KEYWORDS = [
    "java", "spring boot", "spring security", "jpa", "hibernate", "flyway", "liquibase",
    "postgresql", "postgres", "mysql", "mongodb", "redis", "cassandra", "dynamodb",
    "kafka", "rabbitmq", "activemq", "aws", "azure", "gcp", "docker", "kubernetes",
    "kubernetes", "react", "angular", "vue", "nextjs", "typescript", "javascript",
    "python", "fastapi", "django", "flask", "c++", "c#", "go", "golang", "rust",
    "git", "github actions", "jenkins", "prometheus", "grafana", "junit", "mockito",
    "testcontainers", "rest api", "graphql", "grpc", "microservices", "ci/cd"
]

class ResumeAnalysisRequest(BaseModel):
    resume_text: str = Field(..., description="Full text extracted from the candidate's resume")
    job_description: str = Field(..., description="Job description text containing requirements and expectations")

class ResumeAnalysisResponse(BaseModel):
    match_score: float = Field(..., description="Overall match percentage between candidate and job (0.0 to 100.0)")
    extracted_skills: List[str] = Field(..., description="List of recognized technical skills found in the resume")
    feedback: str = Field(..., description="AI feedback on candidate fit, strengths, and missing skills")

class AnswerEvaluationRequest(BaseModel):
    question: str = Field(..., description="The technical/behavioral assessment question")
    candidate_answer: str = Field(..., description="The response written by the candidate")
    reference_answer: str = Field(..., description="A benchmark or reference response showing expected content")

class AnswerEvaluationResponse(BaseModel):
    score: float = Field(..., description="Evaluated score for the answer (0.0 to 100.0)")
    feedback: str = Field(..., description="Detailed feedback on the correctness and quality of the response")


def extract_skills(text: str) -> List[str]:
    """
    Scans the input text for predefined tech skill keywords using word-boundary regular expressions.
    """
    text_lower = text.lower()
    found_skills = []
    
    for skill in TECH_SKILLS_KEYWORDS:
        # Escape special characters in skills like c++ or c#
        escaped_skill = re.escape(skill)
        # Use word boundaries where appropriate (e.g., matching 'java' but not 'javascript' if matching 'java' separately)
        # For skills like 'c++', we check manually since word boundaries (\b) don't match '+' character correctly.
        if "++" in skill or "#" in skill:
            pattern = rf"(?:^|\s){escaped_skill}(?:\s|$|,|\.)"
        else:
            pattern = rf"\b{escaped_skill}\b"
            
        if re.search(pattern, text_lower):
            # Format the output nicely (e.g. title-cased or correct capitalization)
            formatted = skill.title()
            # Special case naming formatting
            if formatted == "C++":
                formatted = "C++"
            elif formatted == "C#":
                formatted = "C#"
            elif formatted == "Nextjs":
                formatted = "Next.js"
            elif formatted == "Ci/Cd":
                formatted = "CI/CD"
            elif formatted == "Rest Api":
                formatted = "REST API"
            elif formatted == "Gcp":
                formatted = "GCP"
            elif formatted == "Aws":
                formatted = "AWS"
            elif formatted == "Jpa":
                formatted = "JPA"
            elif formatted == "Jwt":
                formatted = "JWT"
            elif formatted == "Sql":
                formatted = "SQL"
            
            found_skills.append(formatted)
            
    return list(sorted(set(found_skills)))


@app.get("/health")
def health_check():
    return {"status": "healthy", "spacy_loaded": nlp is not None}


@app.post("/analyze-resume", response_model=ResumeAnalysisResponse)
async def analyze_resume(request: ResumeAnalysisRequest):
    if not request.resume_text.strip() or not request.job_description.strip():
        raise HTTPException(status_code=400, detail="Resume text and job description cannot be empty.")

    # 1. Skill Extraction
    candidate_skills = extract_skills(request.resume_text)
    job_required_skills = extract_skills(request.job_description)
    
    # Calculate skill overlap
    overlap_skills = set(candidate_skills).intersection(set(job_required_skills))
    skill_match_ratio = len(overlap_skills) / len(job_required_skills) if job_required_skills else 0.0
    
    # 2. Text similarity using TF-IDF and Cosine Similarity
    try:
        vectorizer = TfidfVectorizer(stop_words='english')
        tfidf_matrix = vectorizer.fit_transform([request.resume_text, request.job_description])
        cosine_sim = cosine_similarity(tfidf_matrix[0:1], tfidf_matrix[1:2])[0][0]
    except Exception:
        cosine_sim = 0.0

    # 3. Score weighting
    # 60% based on exact required skills overlap, 40% on semantic textual similarity
    weighted_score = (skill_match_ratio * 60.0) + (cosine_sim * 40.0)
    
    # Bind between 0 and 100
    match_score = min(max(weighted_score * 100.0, 0.0), 100.0)
    # Ensure a reasonable minimum match if there are overlapping skills
    if overlap_skills and match_score < 25.0:
        match_score = 25.0 + (match_score * 0.75)
    
    # 4. Generate feedback
    missing_skills = list(set(job_required_skills) - set(candidate_skills))
    
    feedback_parts = []
    feedback_parts.append(f"Candidate possesses {len(candidate_skills)} recognized skills, matching {len(overlap_skills)} of the job requirements.")
    
    if overlap_skills:
        feedback_parts.append(f"Key matching skills: {', '.join(list(overlap_skills)[:5])}.")
    
    if missing_skills:
        feedback_parts.append(f"Consider acquiring these key skills to improve fit: {', '.join(missing_skills[:5])}.")
    else:
        feedback_parts.append("Candidate matches all specified technical keyword requirements.")

    if match_score >= 80:
        feedback_parts.append("Excellent candidate fit. Highly recommended for screening.")
    elif match_score >= 50:
        feedback_parts.append("Moderate match. Suggest technical screening to evaluate depth of skills.")
    else:
        feedback_parts.append("Low overall keyword matching. Review for transferable experience.")

    return ResumeAnalysisResponse(
        match_score=round(match_score, 1),
        extracted_skills=candidate_skills,
        feedback=" ".join(feedback_parts)
    )


@app.post("/evaluate-answer", response_model=AnswerEvaluationResponse)
async def evaluate_answer(request: AnswerEvaluationRequest):
    if not request.candidate_answer.strip():
        return AnswerEvaluationResponse(score=0.0, feedback="Answer is blank. Candidate did not provide a response.")

    # 1. Cosine similarity between candidate and reference answer
    try:
        vectorizer = TfidfVectorizer(stop_words='english')
        tfidf_matrix = vectorizer.fit_transform([request.candidate_answer, request.reference_answer])
        similarity = cosine_similarity(tfidf_matrix[0:1], tfidf_matrix[1:2])[0][0]
    except Exception:
        similarity = 0.0

    score = min(max(similarity * 100.0, 0.0), 100.0)
    
    # 2. Extract technical terms to see if candidate mentions core concepts from reference
    candidate_terms = set(re.findall(r'\b\w{3,}\b', request.candidate_answer.lower()))
    reference_terms = set(re.findall(r'\b\w{3,}\b', request.reference_answer.lower()))
    
    # Remove standard English stopwords
    stopwords = {"the", "and", "for", "that", "this", "with", "have", "you", "your", "are", "not", "but", "can"}
    ref_keywords = reference_terms - stopwords
    matching_keywords = candidate_terms.intersection(ref_keywords)
    
    keyword_coverage = len(matching_keywords) / len(ref_keywords) if ref_keywords else 0.0
    
    # Adjust score based on keyword coverage
    adjusted_score = (score * 0.5) + (keyword_coverage * 50.0)
    
    # Refine score bounds and format feedback
    final_score = min(max(adjusted_score, 5.0), 100.0)
    
    feedback = ""
    if final_score >= 85:
        feedback = "Excellent response. Demonstrates clear conceptual understanding and matches the reference standard closely."
    elif final_score >= 60:
        feedback = f"Good response, covers key points. Shared keyword overlap includes: {', '.join(list(matching_keywords)[:4])}. Could expand with more details."
    else:
        feedback = "Response has low coverage of reference concepts. Key terms were missed. Recommend reviewing core fundamentals."

    return AnswerEvaluationResponse(
        score=round(final_score, 1),
        feedback=feedback
    )
