import {
  type PropsWithChildren,
  createContext,
  useContext,
  useState,
} from "react";

type RegistrationDraft = {
  email: string;
  password: string;
  appleRegistrationToken: string;
  googleRegistrationToken: string;
  kakaoRegistrationToken: string;
  naverRegistrationToken: string;
  setEmailCredentials: (email: string, password: string) => void;
  setAppleRegistrationToken: (token: string) => void;
  setGoogleRegistrationToken: (token: string) => void;
  setKakaoRegistrationToken: (token: string) => void;
  setNaverRegistrationToken: (token: string) => void;
  clearRegistrationDraft: () => void;
};

const RegistrationDraftContext = createContext<RegistrationDraft | null>(null);

export function RegistrationDraftProvider({ children }: PropsWithChildren) {
  const [credentials, setCredentials] = useState({ email: "", password: "" });
  const [appleRegistrationToken, setAppleRegistrationTokenState] = useState<string>("");
  const [googleRegistrationToken, setGoogleRegistrationTokenState] = useState("");
  const [kakaoRegistrationToken, setKakaoRegistrationTokenState] = useState("");
  const [naverRegistrationToken, setNaverRegistrationTokenState] = useState("");

  const value: RegistrationDraft = {
    ...credentials,
    appleRegistrationToken,
    googleRegistrationToken,
    kakaoRegistrationToken,
    naverRegistrationToken,
    setEmailCredentials: (email, password) => {
      setAppleRegistrationTokenState("");
      setCredentials({ email, password });
      setGoogleRegistrationTokenState("");
      setKakaoRegistrationTokenState("");
      setNaverRegistrationTokenState("");
    },
    setGoogleRegistrationToken: (token) => {
      setAppleRegistrationTokenState("");
      setCredentials({ email: "", password: "" });
      setGoogleRegistrationTokenState(token);
      setKakaoRegistrationTokenState("");
      setNaverRegistrationTokenState("");
    },
    setKakaoRegistrationToken: (token) => {
      setAppleRegistrationTokenState("");
      setCredentials({ email: "", password: "" });
      setGoogleRegistrationTokenState("");
      setKakaoRegistrationTokenState(token);
      setNaverRegistrationTokenState("");
    },
    setNaverRegistrationToken: (token) => {
      setAppleRegistrationTokenState("");
      setCredentials({ email: "", password: "" });
      setGoogleRegistrationTokenState("");
      setKakaoRegistrationTokenState("");
      setNaverRegistrationTokenState(token);
    },
    setAppleRegistrationToken: (token: string): void => {
      setCredentials({ email: "", password: "" });
      setAppleRegistrationTokenState(token);
      setGoogleRegistrationTokenState("");
      setKakaoRegistrationTokenState("");
      setNaverRegistrationTokenState("");
    },
    clearRegistrationDraft: () => {
      setCredentials({ email: "", password: "" });
      setAppleRegistrationTokenState("");
      setGoogleRegistrationTokenState("");
      setKakaoRegistrationTokenState("");
      setNaverRegistrationTokenState("");
    },
  };

  return (
    <RegistrationDraftContext.Provider value={value}>
      {children}
    </RegistrationDraftContext.Provider>
  );
}

export function useRegistrationDraft() {
  const context = useContext(RegistrationDraftContext);
  if (!context) {
    throw new Error("RegistrationDraftProvider 내부에서 사용해야 합니다.");
  }
  return context;
}
